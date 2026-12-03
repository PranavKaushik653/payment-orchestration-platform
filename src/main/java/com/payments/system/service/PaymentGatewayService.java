package com.payments.system.service;

import com.payments.system.config.SandboxProperties;
import com.payments.system.dto.PaymentDetails;
import com.payments.system.dto.PaymentResponse;
import com.payments.system.dto.ProviderResult;
import com.payments.system.enums.AttemptStatus;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.PaymentStatus;
import com.payments.system.enums.Provider;
import com.payments.system.exception.PaymentExceptions.*;
import com.payments.system.idempotency.IdempotencyStore;
import com.payments.system.model.Merchant;
import com.payments.system.model.Payment;
import com.payments.system.model.PaymentAttempt;
import com.payments.system.provider.ProviderConnector;
import com.payments.system.provider.ProviderExecutor;
import com.payments.system.repository.PaymentAttemptRepository;
import com.payments.system.repository.PaymentRepository;
import com.payments.system.routing.RoutingEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Intentionally NOT @Transactional: each repository.save() commits on its own, so concurrent
 * duplicates always see committed rows, and no DB transaction is held open during PSP calls.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentGatewayService {

    public record ChargeCommand(Merchant merchant, String idempotencyKey, BigDecimal amount, String currency,
                                PaymentMethod method, PaymentDetails details, UUID sessionId,
                                String orderReference, String webhookUrl) {}

    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final IdempotencyStore idempotencyStore;
    private final RoutingEngine routingEngine;
    private final ProviderExecutor providerExecutor;
    private final PaymentLifecycle lifecycle;
    private final PendingPaymentResolver pendingResolver;
    private final SandboxProperties props;

    public static String scopedKey(String merchantId, String idempotencyKey) {
        return merchantId + ":" + idempotencyKey;
    }

    public PaymentResponse charge(ChargeCommand c) {
        String key = scopedKey(c.merchant().getId(), c.idempotencyKey());

        if (!idempotencyStore.tryAcquire(key)) {
            return replay(key);
        }

        Payment payment = null;
        try {
            validate(c);
            payment = paymentRepository.save(Payment.builder()
                    .idempotencyKey(key)
                    .merchantId(c.merchant().getId())
                    .amount(c.amount())
                    .currency(c.currency().toUpperCase())
                    .paymentMethod(c.method())
                    .status(PaymentStatus.PENDING)
                    .sessionId(c.sessionId())
                    .orderReference(c.orderReference())
                    .webhookUrl(c.webhookUrl())
                    .build());

            payment = execute(payment, c);
            idempotencyStore.complete(key, payment.getId().toString());
            return PaymentResponse.from(payment);

        } catch (RuntimeException e) {
            if (payment != null) {
                try {
                    payment = lifecycle.apply(payment, PaymentStatus.FAILED, "INTERNAL_ERROR", "Unexpected processing error");
                } catch (RuntimeException inner) {
                    log.error("Could not mark payment {} failed", payment.getId(), inner);
                }
                idempotencyStore.complete(key, payment.getId().toString());   // replays return the FAILED record
            } else {
                idempotencyStore.release(key);                                 // nothing was created; allow retry
            }
            throw e;
        }
    }

    public PaymentResponse getPayment(Merchant merchant, UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .filter(p -> p.getMerchantId().equals(merchant.getId()))
                .map(PaymentResponse::from)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId.toString()));
    }

    public PaymentResponse getPublicPayment(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .map(PaymentResponse::from)
                .map(PaymentResponse::toPublic)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId.toString()));
    }

    public List<PaymentResponse> listPayments(Merchant merchant, PaymentStatus status,
                                              PaymentMethod method, Provider provider, String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        return paymentRepository.findTop200ByMerchantIdOrderByCreatedAtDesc(merchant.getId()).stream()
                .filter(p -> status == null || p.getStatus() == status)
                .filter(p -> method == null || p.getPaymentMethod() == method)
                .filter(p -> provider == null || p.getAssignedProvider() == provider)
                .filter(p -> q.isEmpty()
                        || p.getId().toString().toLowerCase().contains(q)
                        || (p.getIdempotencyKey() != null && p.getIdempotencyKey().toLowerCase().contains(q))
                        || (p.getOrderReference() != null && p.getOrderReference().toLowerCase().contains(q)))
                .map(PaymentResponse::from)
                .toList();
    }

    // ───────────────────────── internals ─────────────────────────

    private PaymentResponse replay(String key) {
        long deadline = System.currentTimeMillis() + props.getIdempotencyWaitMs();
        while (true) {
            Optional<String> v = idempotencyStore.get(key);
            if (v.isEmpty()) {
                throw new IdempotencyConflictException("Previous attempt with this Idempotency-Key did not complete; please retry.");
            }
            if (!IdempotencyStore.IN_PROGRESS.equals(v.get())) {
                UUID id = UUID.fromString(v.get());
                Payment p = paymentRepository.findById(id).orElseThrow(() -> new PaymentNotFoundException(id.toString()));
                return PaymentResponse.from(p).withReplayed(true);
            }
            if (System.currentTimeMillis() > deadline) {
                throw new IdempotencyConflictException("A request with this Idempotency-Key is still in progress.");
            }
            try {
                Thread.sleep(25);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IdempotencyConflictException("Interrupted while waiting for in-flight request.");
            }
        }
    }

    private void validate(ChargeCommand c) {
        if (!c.merchant().getAllowedMethods().contains(c.method())) {
            throw new MethodNotAllowedException("Payment method " + c.method() + " is not enabled for this merchant.");
        }
        PaymentDetails d = c.details();
        switch (c.method()) {
            case CARD -> {
                require(d != null && notBlank(d.getCardNumber()), "paymentDetails.cardNumber is required for CARD");
                // Sandbox only: refuse anything that is not a well-known test card so real card numbers are never collected.
                require(SandboxInstruments.isTestCard(d.getCardNumber()), SandboxInstruments.CARD_REJECTED_MESSAGE);
            }
            case UPI -> require(d != null && notBlank(d.getUpiId()), "paymentDetails.upiId is required for UPI");
            case WALLET -> require(d != null && notBlank(d.getWalletId()), "paymentDetails.walletId is required for WALLET");
        }
    }

    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }

    private static void require(boolean ok, String msg) {
        if (!ok) throw new InvalidRequestException(msg);
    }

    private Payment execute(Payment payment, ChargeCommand c) {
        List<ProviderConnector> chain = routingEngine.route(c.merchant().getId(), c.method());
        ProviderResult result = null;
        String fallbackReason = null;
        int attemptNo = 0;

        for (ProviderConnector connector : chain) {
            attemptNo++;
            long t0 = System.nanoTime();
            try {
                result = providerExecutor.execute(connector, payment, c.details(), attemptNo);
                recordAttempt(payment, attemptNo, connector.getProvider(),
                        AttemptStatus.valueOf(result.getStatus().name()), t0, result.getErrorCode(), fallbackReason);
                payment.setAssignedProvider(connector.getProvider());
                break;
            } catch (ProviderUnavailableException e) {
                AttemptStatus s = "TIMEOUT".equals(e.getErrorCode()) ? AttemptStatus.TIMEOUT : AttemptStatus.UNAVAILABLE;
                recordAttempt(payment, attemptNo, connector.getProvider(), s, t0, e.getErrorCode(), fallbackReason);
                fallbackReason = "Failover from " + connector.getProvider() + " (" + e.getErrorCode() + ")";
                result = null;
            }
        }

        if (result == null) {
            return lifecycle.apply(payment, PaymentStatus.FAILED, "ALL_PROVIDERS_UNAVAILABLE",
                    "All providers in the routing chain failed");
        }

        payment.setProviderTransactionId(result.getProviderTransactionId());
        if (result.getStatus() == ProviderResult.Status.SUCCEEDED) {
            return lifecycle.apply(payment, PaymentStatus.SUCCEEDED, null, null);
        }
        if (result.getStatus() == ProviderResult.Status.PROCESSING) {
            Payment processing = lifecycle.apply(payment, PaymentStatus.PROCESSING, null, null);
            pendingResolver.schedule(processing.getId());
            return processing;
        }
        return lifecycle.apply(payment, PaymentStatus.FAILED, result.getErrorCode(), result.getErrorMessage());
    }

    private void recordAttempt(Payment payment, int attemptNo, Provider provider, AttemptStatus status,
                               long startNanos, String errorCode, String fallbackReason) {
        attemptRepository.save(PaymentAttempt.builder()
                .payment(payment)
                .attemptNumber(attemptNo)
                .providerName(provider)
                .status(status)
                .latencyMs((System.nanoTime() - startNanos) / 1_000_000)
                .errorCode(errorCode)
                .fallbackReason(fallbackReason)
                .build());
    }
}
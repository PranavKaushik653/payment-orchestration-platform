package com.payments.system.service;

import com.payments.system.dto.*;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.SessionStatus;
import com.payments.system.exception.PaymentExceptions.IdempotencyConflictException;
import com.payments.system.exception.PaymentExceptions.NotFoundException;
import com.payments.system.idempotency.IdempotencyStore;
import com.payments.system.model.CheckoutSession;
import com.payments.system.model.Merchant;
import com.payments.system.repository.CheckoutSessionRepository;
import com.payments.system.repository.MerchantRepository;
import com.payments.system.security.WebhookUrlPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CheckoutService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final CheckoutSessionRepository sessions;
    private final MerchantRepository merchants;
    private final PaymentGatewayService gateway;
    private final IdempotencyStore idempotencyStore;
    private final WebhookUrlPolicy webhookUrlPolicy;

    @Value("${app.checkout.session-ttl-minutes:30}")
    private long ttlMinutes;

    public SessionResponse create(Merchant merchant, CreateSessionRequest r) {
        if (r.getWebhookUrl() != null && !r.getWebhookUrl().isBlank()) webhookUrlPolicy.requireSafe(r.getWebhookUrl());
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        String token = "cs_test_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        CheckoutSession s = sessions.save(CheckoutSession.builder()
                .token(token)
                .merchantId(merchant.getId())
                .amount(r.getAmount())
                .currency(r.getCurrency().toUpperCase())
                .orderReference(r.getOrderReference())
                .returnUrl(r.getReturnUrl())
                .webhookUrl(r.getWebhookUrl())
                .status(SessionStatus.OPEN)
                .expiresAt(Instant.now().plus(ttlMinutes, ChronoUnit.MINUTES))
                .build());
        return new SessionResponse(s.getId(), s.getToken(), s.getStatus().name(), s.getAmount(), s.getCurrency(),
                s.getOrderReference(), s.getReturnUrl(), s.getWebhookUrl(), s.getExpiresAt());
    }

    public PublicSessionResponse getPublic(String token) {
        CheckoutSession s = load(token);
        Merchant m = merchants.findById(s.getMerchantId())
                .orElseThrow(() -> new NotFoundException("Merchant not found"));
        List<PaymentMethod> methods = m.getAllowedMethods().stream().sorted(Comparator.naturalOrder()).toList();
        return new PublicSessionResponse(m.getName(), s.getAmount(), s.getCurrency(), s.getStatus().name(),
                methods, s.getOrderReference(), s.getReturnUrl(), s.getExpiresAt());
    }

    public PaymentResponse getPublicPayment(String token) {
        CheckoutSession s = load(token);
        if (s.getPaymentId() == null) {
            throw new NotFoundException("No payment recorded for this checkout session yet");
        }
        return gateway.getPublicPayment(s.getPaymentId());
    }

    public PaymentResponse pay(String token, String rawIdempotencyKey, PayRequest req) {
        CheckoutSession s = load(token);
        Merchant m = merchants.findById(s.getMerchantId())
                .orElseThrow(() -> new NotFoundException("Merchant not found"));

        // Keys are scoped per session so two customers can never collide on the same key.
        String sessionScopedKey = s.getId() + ":" + rawIdempotencyKey;

        boolean locked = s.getStatus() == SessionStatus.COMPLETED || s.getStatus() == SessionStatus.PROCESSING;
        if (locked && !idempotencyStore.exists(PaymentGatewayService.scopedKey(m.getId(), sessionScopedKey))) {
            throw new IdempotencyConflictException("This checkout session has already been paid or is processing.");
        }

        return gateway.charge(new PaymentGatewayService.ChargeCommand(
                        m, sessionScopedKey, s.getAmount(), s.getCurrency(), req.getPaymentMethod(),
                        req.getPaymentDetails(), s.getId(), s.getOrderReference(), s.getWebhookUrl()))
                .toPublic();
    }

    private CheckoutSession load(String token) {
        CheckoutSession s = sessions.findByToken(token)
                .orElseThrow(() -> new NotFoundException("Checkout session not found"));
        if (s.getExpiresAt().isBefore(Instant.now())) throw new NotFoundException("Checkout session expired");
        return s;
    }
}

package com.payments.system.service;

import com.payments.system.enums.PaymentStatus;
import com.payments.system.enums.SessionStatus;
import com.payments.system.event.PaymentEventPublisher;
import com.payments.system.model.Payment;
import com.payments.system.repository.CheckoutSessionRepository;
import com.payments.system.repository.PaymentRepository;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Single place where a payment changes state: persist, sync checkout session, emit domain event. */
@Component
@RequiredArgsConstructor
public class PaymentLifecycle {

    private final PaymentRepository paymentRepository;
    private final CheckoutSessionRepository sessionRepository;
    private final PaymentEventPublisher publisher;
    private final MeterRegistry meterRegistry;

    public Payment apply(Payment p, PaymentStatus status, String errorCode, String reason) {
        p.setStatus(status);
        p.setErrorCode(errorCode);
        p.setFailureReason(reason);
        Payment saved = paymentRepository.save(p);

        meterRegistry.counter("payment.status", "status", status.name(),
                "method", saved.getPaymentMethod().name()).increment();
        syncSession(saved);

        String type = eventType(status);
        if (type != null) publisher.publish(saved, type);
        return saved;
    }

    private void syncSession(Payment p) {
        if (p.getSessionId() == null) return;
        sessionRepository.findById(p.getSessionId()).ifPresent(s -> {
            SessionStatus mapped = switch (p.getStatus()) {
                case PROCESSING -> SessionStatus.PROCESSING;
                case SUCCEEDED, REFUNDED, PARTIAL_REFUNDED -> SessionStatus.COMPLETED;
                case FAILED -> SessionStatus.FAILED;
                default -> s.getStatus();
            };
            s.setStatus(mapped);
            s.setPaymentId(p.getId());
            sessionRepository.save(s);
        });
    }

    private String eventType(PaymentStatus s) {
        return switch (s) {
            case PROCESSING -> "payment.processing";
            case SUCCEEDED -> "payment.succeeded";
            case FAILED -> "payment.failed";
            case REFUNDED -> "payment.refunded";
            case PARTIAL_REFUNDED -> "payment.partially_refunded";
            default -> null;
        };
    }
}

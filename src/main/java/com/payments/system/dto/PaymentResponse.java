package com.payments.system.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.PaymentStatus;
import com.payments.system.enums.Provider;
import com.payments.system.model.Payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaymentResponse(UUID paymentId, String merchantId, String idempotencyKey, String orderReference,
                              BigDecimal amount, BigDecimal refundedAmount, String currency,
                              PaymentMethod paymentMethod, PaymentStatus status,
                              String errorCode, String failureReason,
                              Provider assignedProvider, String providerTransactionId,
                              boolean replayed, Instant createdAt, Instant updatedAt) {

    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getMerchantId(), p.getIdempotencyKey(), p.getOrderReference(),
                p.getAmount(), p.getRefundedAmount(), p.getCurrency(), p.getPaymentMethod(),
                p.getStatus(), p.getErrorCode(), p.getFailureReason(), p.getAssignedProvider(),
                p.getProviderTransactionId(), false, p.getCreatedAt(), p.getUpdatedAt());
    }

    public PaymentResponse withReplayed(boolean replayed) {
        return new PaymentResponse(paymentId, merchantId, idempotencyKey, orderReference, amount, refundedAmount, currency,
                paymentMethod, status, errorCode, failureReason, assignedProvider, providerTransactionId,
                replayed, createdAt, updatedAt);
    }

    /** Customer-facing view: strips merchant id, idempotency key, and all PSP details. */
    public PaymentResponse toPublic() {
        return new PaymentResponse(paymentId, null, null, orderReference, amount, refundedAmount, currency,
                paymentMethod, status, errorCode, failureReason, null, null,
                replayed, createdAt, updatedAt);
    }
}

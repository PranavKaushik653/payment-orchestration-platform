package com.payments.system.dto;

import com.payments.system.model.WebhookDelivery;

import java.time.Instant;
import java.util.UUID;

public record WebhookDeliveryResponse(UUID id, String eventId, String eventType, UUID paymentId,
                                      String targetUrl, String signature, Integer httpStatus, int attemptCount,
                                      String status, String lastError, Instant deliveredAt,
                                      Instant createdAt, String payload) {
    public static WebhookDeliveryResponse from(WebhookDelivery d) {
        return new WebhookDeliveryResponse(d.getId(), d.getEventId(), d.getEventType(), d.getPaymentId(),
                d.getTargetUrl(), d.getSignature(), d.getHttpStatus(), d.getAttemptCount(), d.getStatus().name(),
                d.getLastError(), d.getDeliveredAt(), d.getCreatedAt(), d.getPayload());
    }
}
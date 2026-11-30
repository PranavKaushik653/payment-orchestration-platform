package com.payments.system.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record PaymentEvent(String eventId, String eventType, UUID paymentId, String merchantId,
                           String targetUrl, Instant occurredAt, Map<String, Object> data) {}

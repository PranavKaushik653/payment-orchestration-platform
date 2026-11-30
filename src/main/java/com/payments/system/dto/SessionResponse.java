package com.payments.system.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SessionResponse(UUID sessionId, String sessionToken, String status, BigDecimal amount,
                              String currency, String orderReference, String returnUrl,
                              String webhookUrl, Instant expiresAt) {}

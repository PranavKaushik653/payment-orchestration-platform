package com.payments.system.dto;


import com.payments.system.enums.AttemptStatus;
import com.payments.system.enums.Provider;
import com.payments.system.model.PaymentAttempt;

import java.time.Instant;

public record AttemptResponse(int attemptNumber, Provider providerName, AttemptStatus status,
                              long latencyMs, String errorCode, String fallbackReason, Instant createdAt) {
    public static AttemptResponse from(PaymentAttempt a) {
        return new AttemptResponse(a.getAttemptNumber(), a.getProviderName(), a.getStatus(),
                a.getLatencyMs(), a.getErrorCode(), a.getFallbackReason(), a.getCreatedAt());
    }
}
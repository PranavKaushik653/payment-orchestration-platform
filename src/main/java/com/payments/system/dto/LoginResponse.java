package com.payments.system.dto;

import java.time.Instant;

public record LoginResponse(String token, Instant expiresAt, String username, String merchantId, String merchantName) {}

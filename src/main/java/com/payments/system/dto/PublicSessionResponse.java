package com.payments.system.dto;

import com.payments.system.enums.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PublicSessionResponse(String merchantName, BigDecimal amount, String currency, String status,
                                    List<PaymentMethod> enabledPaymentMethods, String orderReference,
                                    String returnUrl, Instant expiresAt) {}
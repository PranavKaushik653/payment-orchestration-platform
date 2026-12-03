package com.payments.system.dto;

import com.payments.system.enums.PaymentMethod;

import java.util.List;

public record AccountResponse(String merchantId, String name, String publicKey, String apiKeyPrefix,
                              String webhookUrl, String webhookSecret, List<PaymentMethod> allowedMethods) {}

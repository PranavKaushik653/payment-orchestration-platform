package com.payments.system.dto;

import jakarta.validation.constraints.Size;

/** A null or blank value clears the merchant's webhook URL (deliveries then go to the built-in sandbox inbox). */
public record WebhookUrlRequest(@Size(max = 1024) String webhookUrl) {}

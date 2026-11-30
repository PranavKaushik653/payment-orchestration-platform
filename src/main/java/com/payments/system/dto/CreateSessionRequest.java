package com.payments.system.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
public class CreateSessionRequest {
    @NotNull @DecimalMin("0.01") @Digits(integer = 15, fraction = 4)
    private BigDecimal amount;

    @NotBlank @Size(min = 3, max = 3, message = "currency must be a 3-letter ISO code")
    private String currency;

    @Size(max = 128)
    private String orderReference;

    @Size(max = 1024) @Pattern(regexp = "^https?://.*", message = "returnUrl must be http(s)")
    private String returnUrl;

    @Size(max = 1024) @Pattern(regexp = "^https?://.*", message = "webhookUrl must be http(s)")
    private String webhookUrl;
}
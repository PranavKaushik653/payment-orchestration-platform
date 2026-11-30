package com.payments.system.dto;

import com.payments.system.enums.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CreatePaymentRequest {

    @NotNull(message = "amount is required")
    @DecimalMin(value = "0.01", message = "amount must be greater than zero")
    @Digits(integer = 15, fraction = 4, message = "amount format invalid")
    private BigDecimal amount;

    @NotBlank(message = "currency is required")
    @Size(min = 3, max = 3, message = "currency must be a 3-letter ISO code (e.g. USD)")
    private String currency;

    @NotNull(message = "paymentMethod is required (CARD, UPI or WALLET)")
    private PaymentMethod paymentMethod;

    @Size(max = 128)
    private String orderReference;

    @Valid
    private PaymentDetails paymentDetails;
}


package com.payments.system.dto;

import com.payments.system.enums.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class PayRequest {
    @NotNull(message = "paymentMethod is required (CARD, UPI or WALLET)")
    private PaymentMethod paymentMethod;
    @Valid
    private PaymentDetails paymentDetails;
}

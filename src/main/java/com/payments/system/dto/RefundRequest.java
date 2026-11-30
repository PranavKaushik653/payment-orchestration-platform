package com.payments.system.dto;

import jakarta.validation.constraints.DecimalMin;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
public class RefundRequest {
    @DecimalMin(value = "0.01", message = "amount must be greater than zero")
    private BigDecimal amount;
}
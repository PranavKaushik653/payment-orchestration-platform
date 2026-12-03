package com.payments.system.dto;

import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@NoArgsConstructor
public class PaymentDetails {
    private String cardNumber;
    private String cardExpiry;
    private String cardCvv;
    private String upiId;
    private String walletId;

    /** Never expose card data through logs or exception messages. */
    @Override
    public String toString() {
        return "PaymentDetails[redacted]";
    }
}

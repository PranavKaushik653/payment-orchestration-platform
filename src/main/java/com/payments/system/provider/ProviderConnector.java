package com.payments.system.provider;

import com.payments.system.dto.PaymentDetails;
import com.payments.system.dto.ProviderResult;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.Provider;
import com.payments.system.model.Payment;

import java.util.Set;

public interface ProviderConnector {
    Provider getProvider();
    Set<PaymentMethod> supportedMethods();

    /** Throws ProviderUnavailableException for timeouts/503. Business declines are returned as FAILED results. */
    ProviderResult process(Payment payment, PaymentDetails details, int attemptNumber);

    default boolean supports(PaymentMethod method) { return supportedMethods().contains(method); }
}
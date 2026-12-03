package com.payments.system.provider;

import com.payments.system.dto.PaymentDetails;
import com.payments.system.dto.ProviderResult;
import com.payments.system.exception.PaymentExceptions.ProviderUnavailableException;
import com.payments.system.model.Payment;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

@Component
@RequiredArgsConstructor
public class ProviderExecutor {

    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;

    /** Circuit breakers and retries are keyed per merchant + provider, so tenants are isolated from each other. */
    public static String breakerName(String merchantId, com.payments.system.enums.Provider provider) {
        return merchantId + ":" + provider.name();
    }

    public ProviderResult execute(ProviderConnector connector, Payment payment, PaymentDetails details, int attemptNumber) {
        String name = breakerName(payment.getMerchantId(), connector.getProvider());
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker(name);
        Retry retry = retryRegistry.retry(name);

        Supplier<ProviderResult> call = () -> connector.process(payment, details, attemptNumber);
        Supplier<ProviderResult> guarded = Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(cb, call));
        try {
            return guarded.get();
        } catch (CallNotPermittedException e) {
            throw new ProviderUnavailableException(connector.getProvider().name(), "CIRCUIT_OPEN", "circuit breaker is open");
        }
    }
}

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

    public ProviderResult execute(ProviderConnector connector, Payment payment, PaymentDetails details, int attemptNumber) {
        String name = connector.getProvider().name();
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker(name);
        Retry retry = retryRegistry.retry(name);

        Supplier<ProviderResult> call = () -> connector.process(payment, details, attemptNumber);
        Supplier<ProviderResult> guarded = Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(cb, call));
        try {
            return guarded.get();
        } catch (CallNotPermittedException e) {
            throw new ProviderUnavailableException(name, "CIRCUIT_OPEN", "circuit breaker is open");
        }
    }
}

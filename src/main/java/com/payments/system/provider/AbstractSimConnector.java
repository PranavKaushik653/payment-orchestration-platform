package com.payments.system.provider;

import com.payments.system.config.SandboxProperties;
import com.payments.system.dto.PaymentDetails;
import com.payments.system.dto.ProviderResult;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.Provider;
import com.payments.system.enums.ProviderHealthStatus;
import com.payments.system.exception.PaymentExceptions.ProviderUnavailableException;
import com.payments.system.model.Payment;
import lombok.extern.slf4j.Slf4j;

import java.math.RoundingMode;
import java.util.Set;
import java.util.UUID;

@Slf4j
public abstract class AbstractSimConnector implements ProviderConnector {

    private final Provider provider;
    private final String txnPrefix;
    private final Set<PaymentMethod> methods;
    private final ProviderHealthRegistry health;
    private final SandboxProperties props;

    protected AbstractSimConnector(Provider provider, String txnPrefix, Set<PaymentMethod> methods,
                                   ProviderHealthRegistry health, SandboxProperties props) {
        this.provider = provider;
        this.txnPrefix = txnPrefix;
        this.methods = methods;
        this.health = health;
        this.props = props;
    }

    @Override public Provider getProvider() { return provider; }
    @Override public Set<PaymentMethod> supportedMethods() { return methods; }

    @Override
    public ProviderResult process(Payment payment, PaymentDetails details, int attemptNumber) {
        ProviderHealthStatus h = health.get(payment.getMerchantId(), provider);
        if (h == ProviderHealthStatus.DOWN) {
            throw new ProviderUnavailableException(provider.name(), "PROVIDER_DOWN", "503 Service Unavailable (chaos: DOWN)");
        }
        if (h == ProviderHealthStatus.DEGRADED_LATENCY) {
            sleep(props.getDegradedLatencyMs());
        }
        // Sandbox trigger: amounts ending in .99 make the PRIMARY (attempt #1) time out
        if (attemptNumber == 1 && payment.getAmount().setScale(2, RoundingMode.HALF_UP).toPlainString().endsWith(".99")) {
            sleep(props.getTimeoutMs());
            throw new ProviderUnavailableException(provider.name(), "TIMEOUT", "Gateway timeout (sandbox .99 trigger)");
        }
        return decide(payment, details);
    }

    private ProviderResult decide(Payment payment, PaymentDetails d) {
        String ref = null;
        if (d != null) {
            ref = switch (payment.getPaymentMethod()) {
                case CARD -> d.getCardNumber() == null ? null : d.getCardNumber().replaceAll("[\\s-]", "");
                case UPI -> d.getUpiId();
                case WALLET -> d.getWalletId();
            };
        }
        if (ref != null) {
            if (ref.equals("4000000000000002") || ref.equalsIgnoreCase("fail@upi") || ref.equalsIgnoreCase("fail@wallet")) {
                return ProviderResult.failed("INSUFFICIENT_FUNDS", "Insufficient funds (sandbox)");
            }
            if (ref.equalsIgnoreCase("pending@upi")) {
                return ProviderResult.processing(newTxnId());
            }
        }
        return ProviderResult.succeeded(newTxnId());   // 4111111111111111, success@upi, and any other instrument
    }

    private String newTxnId() {
        return txnPrefix + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
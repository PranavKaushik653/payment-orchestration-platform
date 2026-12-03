package com.payments.system.provider;

import com.payments.system.config.SandboxProperties;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.Provider;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class CashfreeSimConnector extends AbstractSimConnector {
    public CashfreeSimConnector(ProviderHealthRegistry health, SandboxProperties props) {
        super(Provider.CASHFREE_SIM, "cf_sim_",
                Set.of(PaymentMethod.CARD, PaymentMethod.UPI, PaymentMethod.WALLET), health, props);
    }
}
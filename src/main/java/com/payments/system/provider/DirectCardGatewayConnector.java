package com.payments.system.provider;

import com.payments.system.config.SandboxProperties;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.Provider;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class DirectCardGatewayConnector extends AbstractSimConnector {
    public DirectCardGatewayConnector(ProviderHealthRegistry health, SandboxProperties props) {
        super(Provider.DIRECT_CARD_GATEWAY, "dcg_sim_", Set.of(PaymentMethod.CARD), health, props);
    }
}
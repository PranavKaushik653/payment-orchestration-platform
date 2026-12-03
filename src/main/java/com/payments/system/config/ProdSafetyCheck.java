package com.payments.system.config;

import com.payments.system.security.ProdSafetyRules;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/** In the 'prod' profile the app refuses to start with an insecure configuration. */
@Component
@Profile("prod")
public class ProdSafetyCheck {

    private final boolean demoEnabled;
    private final String corsOrigins;
    private final boolean corsAllowLocalhost;
    private final boolean webhookAllowHttp;
    private final boolean webhookAllowPrivate;
    private final boolean rateLimitEnabled;

    public ProdSafetyCheck(@Value("${app.demo.enabled:false}") boolean demoEnabled,
                           @Value("${app.cors.allowed-origins:}") String corsOrigins,
                           @Value("${app.cors.allow-localhost:false}") boolean corsAllowLocalhost,
                           @Value("${app.webhook.allow-http:false}") boolean webhookAllowHttp,
                           @Value("${app.webhook.allow-private-hosts:false}") boolean webhookAllowPrivate,
                           @Value("${app.ratelimit.enabled:true}") boolean rateLimitEnabled) {
        this.demoEnabled = demoEnabled;
        this.corsOrigins = corsOrigins;
        this.corsAllowLocalhost = corsAllowLocalhost;
        this.webhookAllowHttp = webhookAllowHttp;
        this.webhookAllowPrivate = webhookAllowPrivate;
        this.rateLimitEnabled = rateLimitEnabled;
    }

    @PostConstruct
    void check() {
        List<String> problems = ProdSafetyRules.findProblems(demoEnabled, corsOrigins, corsAllowLocalhost,
                webhookAllowHttp, webhookAllowPrivate, rateLimitEnabled);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Refusing to start in the 'prod' profile:\n - " + String.join("\n - ", problems));
        }
    }
}

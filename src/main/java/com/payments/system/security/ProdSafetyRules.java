package com.payments.system.security;

import java.util.ArrayList;
import java.util.List;

/** Pure rules for the fail-fast startup check in the 'prod' profile. */
public final class ProdSafetyRules {

    private ProdSafetyRules() {}

    public static List<String> findProblems(boolean demoEnabled, String corsOrigins, boolean corsAllowLocalhost,
                                            boolean webhookAllowHttp, boolean webhookAllowPrivate,
                                            boolean rateLimitEnabled) {
        List<String> problems = new ArrayList<>();
        if (demoEnabled) problems.add("app.demo.enabled must be false (the demo profile seeds publicly known credentials)");
        if (corsOrigins == null || corsOrigins.isBlank()) problems.add("APP_CORS_ALLOWED_ORIGINS must list your UI origin(s)");
        if (corsAllowLocalhost) problems.add("app.cors.allow-localhost must be false");
        if (webhookAllowHttp) problems.add("app.webhook.allow-http must be false");
        if (webhookAllowPrivate) problems.add("app.webhook.allow-private-hosts must be false");
        if (!rateLimitEnabled) problems.add("app.ratelimit.enabled must be true");
        return problems;
    }
}

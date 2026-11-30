package com.payments.system.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.sandbox")
@Data
public class SandboxProperties {
    private long timeoutMs = 300;
    private long degradedLatencyMs = 800;
    private long pendingMinMs = 3000;
    private long pendingMaxMs = 5000;
    private long idempotencyWaitMs = 15000;
}

package com.payments.system.config;

import com.payments.system.enums.PaymentMethod;
import com.payments.system.model.ConsoleUser;
import com.payments.system.model.Merchant;
import com.payments.system.repository.ConsoleUserRepository;
import com.payments.system.repository.MerchantRepository;
import com.payments.system.security.ApiKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.HashSet;

/**
 * Local-development convenience only: runs when app.demo.enabled=true (the 'demo' profile, and tests).
 * Never active in production: the 'prod' profile refuses to start with it enabled.
 */
@Component
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DEMO_MERCHANT_ID = "merch_demo_01";
    public static final String DEMO_SECRET_KEY = "sk_test_demo_secret";

    private final MerchantRepository merchants;
    private final ConsoleUserRepository users;
    private final PasswordEncoder encoder;

    @Value("${app.demo.webhook-url:}")
    private String demoWebhookUrl;
    @Value("${app.demo.console-username:demo}")
    private String demoUsername;
    @Value("${app.demo.console-password:}")
    private String demoPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (!merchants.existsById(DEMO_MERCHANT_ID)) {
            merchants.save(Merchant.builder()
                    .id(DEMO_MERCHANT_ID)
                    .name("Demo Merchant")
                    .publicKey("pk_test_demo_public")
                    .secretKeyHash(ApiKeys.hash(DEMO_SECRET_KEY))
                    .secretKeyPrefix(ApiKeys.prefix(DEMO_SECRET_KEY))
                    .allowedMethods(new HashSet<>(EnumSet.allOf(PaymentMethod.class)))
                    .webhookUrl(demoWebhookUrl == null || demoWebhookUrl.isBlank() ? null : demoWebhookUrl)
                    .webhookSecret("whsec_test_demo_secret")
                    .build());
        }
        if (!demoPassword.isBlank() && !users.existsByUsername(demoUsername)) {
            users.save(ConsoleUser.builder()
                    .username(demoUsername)
                    .passwordHash(encoder.encode(demoPassword))
                    .merchantId(DEMO_MERCHANT_ID)
                    .build());
        }
        log.warn("DEMO MODE: seeded merchant {} and console user '{}' with publicly known credentials. Never use in production.",
                DEMO_MERCHANT_ID, demoUsername);
    }
}

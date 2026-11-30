package com.payments.system.config;

import com.payments.system.enums.PaymentMethod;
import com.payments.system.model.Merchant;
import com.payments.system.repository.MerchantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.HashSet;

@Component
@RequiredArgsConstructor
@Slf4j
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DEMO_MERCHANT_ID = "merch_demo_01";

    private final MerchantRepository merchants;

    @Value("${app.demo.webhook-url:}")
    private String demoWebhookUrl;

    @Override
    public void run(ApplicationArguments args) {
        if (merchants.existsById(DEMO_MERCHANT_ID)) return;
        merchants.save(Merchant.builder()
                .id(DEMO_MERCHANT_ID)
                .name("Demo Merchant")
                .publicKey("pk_test_demo_public")
                .secretKey("sk_test_demo_secret")
                .admin(true)
                .allowedMethods(new HashSet<>(EnumSet.of(PaymentMethod.CARD, PaymentMethod.UPI, PaymentMethod.WALLET)))
                .webhookUrl(demoWebhookUrl == null || demoWebhookUrl.isBlank() ? null : demoWebhookUrl)
                .webhookSecret("whsec_test_demo_secret")
                .build());
        log.info("Seeded demo merchant {} (sk_test_demo_secret)", DEMO_MERCHANT_ID);
    }
}

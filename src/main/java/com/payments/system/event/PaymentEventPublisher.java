package com.payments.system.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.system.config.KafkaConfig;
import com.payments.system.model.Merchant;
import com.payments.system.model.Payment;
import com.payments.system.repository.MerchantRepository;
import com.payments.system.webhook.WebhookDispatcher;
import com.payments.system.webhook.WebhookSigner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentEventPublisher {

    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplate;
    private final ObjectMapper mapper;
    private final WebhookDispatcher dispatcher;
    private final MerchantRepository merchantRepository;

    @Value("${app.kafka.enabled:false}")
    private boolean kafkaEnabled;

    public void publish(Payment p, String eventType) {
        Merchant m = merchantRepository.findById(p.getMerchantId()).orElse(null);
        if (m == null) {
            log.warn("No merchant {} for payment {}; skipping event", p.getMerchantId(), p.getId());
            return;
        }
        String target = firstNonBlank(p.getWebhookUrl(), m.getWebhookUrl(), WebhookDispatcher.INTERNAL_SINK);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paymentId", p.getId().toString());
        data.put("merchantId", p.getMerchantId());
        data.put("orderReference", p.getOrderReference());
        data.put("status", p.getStatus().name());
        data.put("amount", p.getAmount().toPlainString());
        data.put("refundedAmount", p.getRefundedAmount().toPlainString());
        data.put("currency", p.getCurrency());
        data.put("paymentMethod", p.getPaymentMethod().name());
        data.put("errorCode", p.getErrorCode());

        PaymentEvent event = new PaymentEvent(UUID.randomUUID().toString(), eventType, p.getId(),
                p.getMerchantId(), target, Instant.now(), data);
        afterCommit(() -> send(event));
    }

    private void send(PaymentEvent event) {
        if (kafkaEnabled) {
            KafkaTemplate<String, String> template = kafkaTemplate.getIfAvailable();
            if (template != null) {
                try {
                    String json = mapper.writeValueAsString(event);
                    template.send(KafkaConfig.EVENTS_TOPIC, event.paymentId().toString(), json)
                            .whenComplete((result, err) -> {
                                if (err != null) {
                                    log.warn("Kafka publish failed for {}; falling back to in-process dispatch: {}",
                                            event.eventId(), err.getMessage());
                                    fallbackDispatch(event);
                                }
                            });
                    return;
                } catch (Exception e) {
                    log.warn("Kafka unavailable ({}); falling back to in-process dispatch", e.getMessage());
                }
            }
        }
        fallbackDispatch(event);
    }

    private void fallbackDispatch(PaymentEvent event) {
        try {
            dispatcher.dispatch(event);
        } catch (Exception e) {
            log.warn("Webhook {} not delivered ({}); replay via /api/v1/console/webhooks/{{id}}/replay",
                    event.eventId(), e.getMessage());
        }
    }

    private void afterCommit(Runnable r) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { r.run(); }
            });
        } else {
            r.run();
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v;
        return null;
    }
}

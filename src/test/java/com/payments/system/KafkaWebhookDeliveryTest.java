package com.payments.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.payments.system.enums.DeliveryStatus;
import com.payments.system.model.WebhookDelivery;
import com.payments.system.repository.WebhookDeliveryRepository;
import com.payments.system.webhook.SandboxWebhookSink;
import com.payments.system.webhook.WebhookSigner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "app.kafka.enabled=true",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EmbeddedKafka(partitions = 1)
@DisplayName("Kafka webhook delivery")
class KafkaWebhookDeliveryTest extends AbstractIntegrationTest {

    @Autowired WebhookDeliveryRepository deliveries;
    @Autowired SandboxWebhookSink sink;

    @Test
    @DisplayName("Completed payment -> payment.events -> signed webhook -> delivery logged")
    void paymentSucceeded_isPublishedSignedAndLogged() throws Exception {
        String token = createSession("333.00");
        JsonNode paid = payWithToken(token, "CARD", CARD_OK);
        UUID paymentId = UUID.fromString(paid.get("paymentId").asText());

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            List<WebhookDelivery> list = deliveries.findByPaymentIdOrderByCreatedAtAsc(paymentId);
            assertThat(list).hasSize(1);
            assertThat(list.get(0).getStatus()).isEqualTo(DeliveryStatus.DELIVERED);
        });

        WebhookDelivery d = deliveries.findByPaymentIdOrderByCreatedAtAsc(paymentId).get(0);
        assertThat(d.getEventType()).isEqualTo("payment.succeeded");
        assertThat(d.getHttpStatus()).isEqualTo(200);
        assertThat(d.getAttemptCount()).isEqualTo(1);
        assertThat(d.getDeliveredAt()).isNotNull();
        assertThat(d.getTargetUrl()).startsWith("internal:");

        JsonNode payload = om.readTree(d.getPayload());
        assertThat(payload.get("type").asText()).isEqualTo("payment.succeeded");
        assertThat(payload.get("data").get("paymentId").asText()).isEqualTo(paymentId.toString());

        String expected = "sha256=" + WebhookSigner.sign(WEBHOOK_SECRET, d.getPayload());
        assertThat(d.getSignature()).isEqualTo(expected);
        assertThat(sink.recentFor(MERCHANT_ID))
                .anySatisfy(w -> {
                    assertThat(w.payload()).isEqualTo(d.getPayload());
                    assertThat(w.signature()).isEqualTo(expected);
                });

        // manual replay works and increments attempt_count
        mockMvc.perform(post("/api/v1/console/webhooks/" + d.getId() + "/replay").header("X-API-Key", SK));
        assertThat(deliveries.findById(d.getId()).orElseThrow().getAttemptCount()).isEqualTo(2);
    }
}

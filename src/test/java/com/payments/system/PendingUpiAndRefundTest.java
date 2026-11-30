package com.payments.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.payments.system.model.WebhookDelivery;
import com.payments.system.repository.WebhookDeliveryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Async pending UPI + refunds (Kafka disabled, in-process webhook fallback)")
class PendingUpiAndRefundTest extends AbstractIntegrationTest {

    @Autowired WebhookDeliveryRepository deliveries;

    @Test
    @DisplayName("pending@upi returns PROCESSING, then resolves to SUCCEEDED with two webhooks")
    void pendingUpiResolvesAsync() throws Exception {
        String token = createSession("80.00");
        JsonNode first = payWithToken(token, "UPI", upi("pending@upi"));
        assertThat(first.get("status").asText()).isEqualTo("PROCESSING");
        UUID id = UUID.fromString(first.get("paymentId").asText());

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            JsonNode session = om.readTree(mockMvc.perform(get("/api/v1/checkout/sessions/" + token))
                    .andReturn().getResponse().getContentAsString());
            assertThat(session.get("status").asText()).isEqualTo("COMPLETED");
        });

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            List<WebhookDelivery> list = deliveries.findByPaymentIdOrderByCreatedAtAsc(id);
            assertThat(list).extracting(WebhookDelivery::getEventType)
                    .containsExactly("payment.processing", "payment.succeeded");
        });
    }

    @Test
    @DisplayName("Partial then full refund -> PARTIAL_REFUNDED then REFUNDED; over-refund rejected")
    void refunds() throws Exception {
        JsonNode p = charge("100.00", "CARD", CARD_OK);
        String id = p.get("paymentId").asText();

        JsonNode partial = refund(id, "{\"amount\": 30.00}");
        assertThat(partial.get("status").asText()).isEqualTo("PARTIAL_REFUNDED");
        assertThat(partial.get("refundedAmount").decimalValue()).isEqualByComparingTo("30.00");

        int overStatus = mockMvc.perform(post("/api/v1/payments/" + id + "/refund").header("X-API-Key", SK)
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 80.00}")).andReturn().getResponse().getStatus();
        assertThat(overStatus).isEqualTo(422);

        JsonNode full = refund(id, "{}");   // omitted amount = refund the remaining 70.00
        assertThat(full.get("status").asText()).isEqualTo("REFUNDED");
        assertThat(full.get("refundedAmount").decimalValue()).isEqualByComparingTo("100.00");
    }

    private JsonNode refund(String id, String body) throws Exception {
        return om.readTree(mockMvc.perform(post("/api/v1/payments/" + id + "/refund").header("X-API-Key", SK)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getContentAsString());
    }
}

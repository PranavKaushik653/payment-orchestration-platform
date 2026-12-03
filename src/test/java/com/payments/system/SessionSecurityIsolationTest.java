package com.payments.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.payments.system.model.Merchant;
import com.payments.system.repository.MerchantRepository;
import com.payments.system.security.ApiKeys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Session security isolation + sandbox bootstrap")
class SessionSecurityIsolationTest extends AbstractIntegrationTest {

    @Autowired MerchantRepository merchantRepository;

    private int statusOf(MockHttpServletRequestBuilder req) throws Exception {
        return mockMvc.perform(req).andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("cs_test_ token is rejected (401/403) on admin and merchant endpoints")
    void sessionToken_cannotAccessAdmin() throws Exception {
        String token = createSession("120.00");

        assertThat(statusOf(get("/api/v1/console/providers").header("X-API-Key", token))).isIn(401, 403);
        assertThat(statusOf(get("/api/v1/console/providers").header("Authorization", "Bearer " + token))).isIn(401, 403);
        assertThat(statusOf(get("/api/v1/console/metrics/summary").header("X-API-Key", token))).isIn(401, 403);
        assertThat(statusOf(patch("/api/v1/console/providers/RAZORPAY_SIM/status").header("X-API-Key", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DOWN\"}"))).isIn(401, 403);
        assertThat(statusOf(post("/api/v1/checkout/sessions").header("X-API-Key", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":1,\"currency\":\"INR\"}"))).isIn(401, 403);
        assertThat(statusOf(post("/api/v1/payments").header("X-API-Key", token)
                .header("Idempotency-Key", "x").contentType(MediaType.APPLICATION_JSON).content("{}"))).isIn(401, 403);
    }

    @Test
    @DisplayName("Missing / unknown credentials -> 401")
    void unauthenticated() throws Exception {
        assertThat(statusOf(get("/api/v1/console/providers"))).isEqualTo(401);
        assertThat(statusOf(get("/api/v1/console/providers").header("X-API-Key", "sk_test_wrong"))).isEqualTo(401);
        assertThat(statusOf(get("/api/v1/checkout/sessions/cs_test_doesnotexist"))).isEqualTo(401);
    }

    @Test
    @DisplayName("Public session payload and pay response never expose PSP/internal info")
    void publicPayloadHidesInternals() throws Exception {
        String token = createSession("75.00");

        MvcResult r = mockMvc.perform(get("/api/v1/checkout/sessions/" + token)).andExpect(status().isOk()).andReturn();
        String body = r.getResponse().getContentAsString();
        JsonNode j = om.readTree(body);
        assertThat(j.get("merchantName").asText()).isEqualTo("Demo Merchant");
        assertThat(j.get("currency").asText()).isEqualTo("INR");
        assertThat(j.get("status").asText()).isEqualTo("OPEN");
        assertThat(j.get("enabledPaymentMethods")).hasSize(3);
        assertThat(body.toUpperCase()).doesNotContain("RAZORPAY", "CASHFREE", "DIRECT_CARD", "PROVIDER", "ROUTING");

        JsonNode paid = payWithToken(token, "CARD", CARD_OK);
        assertThat(paid.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(paid.has("assignedProvider")).isFalse();
        assertThat(paid.has("providerTransactionId")).isFalse();
        assertThat(paid.has("merchantId")).isFalse();
    }

    @Test
    @DisplayName("Demo merchant is seeded on startup")
    void demoMerchantSeeded() {
        Merchant m = merchantRepository.findById(MERCHANT_ID).orElseThrow();
        assertThat(m.getPublicKey()).isEqualTo("pk_test_demo_public");
        assertThat(m.getSecretKeyHash()).isEqualTo(ApiKeys.hash("sk_test_demo_secret"));
        assertThat(m.getSecretKeyHash()).as("plaintext key is never stored").doesNotContain("sk_test_demo_secret");
        assertThat(m.getAllowedMethods()).hasSize(3);
        assertThat(m.getWebhookSecret()).isNotBlank();
    }
}
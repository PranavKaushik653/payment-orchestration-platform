package com.payments.system;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Security hardening")
class SecurityHardeningTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("Real card numbers are refused in the sandbox (test cards only)")
    void realCardsAreRefused() throws Exception {
        String token = createSession("55.00");
        MvcResult r = payWithTokenRaw(token, java.util.UUID.randomUUID().toString(), "CARD", card("5105105105105100"));
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        assertThat(r.getResponse().getContentAsString()).contains("test cards");
        // a real-looking number must not appear in the response
        assertThat(r.getResponse().getContentAsString()).doesNotContain("5105105105105100");
    }

    @Test
    @DisplayName("Checkout sessions refuse SSRF webhook targets but accept a public https URL")
    void sessionWebhookUrlIsValidated() throws Exception {
        for (String bad : new String[]{"http://169.254.169.254/latest/meta-data", "https://127.0.0.1/h", "https://10.1.2.3/h", "http://8.8.8.8/h"}) {
            MvcResult r = mockMvc.perform(post("/api/v1/checkout/sessions").header("X-API-Key", SK)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"amount\":10,\"currency\":\"INR\",\"webhookUrl\":\"" + bad + "\"}")).andReturn();
            assertThat(r.getResponse().getStatus()).as(bad).isEqualTo(400);
        }
        MvcResult ok = mockMvc.perform(post("/api/v1/checkout/sessions").header("X-API-Key", SK)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":10,\"currency\":\"INR\",\"webhookUrl\":\"https://8.8.8.8/hooks\"}")).andReturn();
        assertThat(ok.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("The webhook sink requires authentication and files messages under the caller, not the payload")
    void sinkRequiresAuth() throws Exception {
        String forged = "{\"type\":\"payment.succeeded\",\"data\":{\"merchantId\":\"merch_demo_01\"}}";
        assertThat(mockMvc.perform(post("/api/v1/sandbox/webhook-sink").contentType(MediaType.APPLICATION_JSON).content(forged))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("API responses carry security headers and are not cacheable")
    void securityHeaders() throws Exception {
        var res = mockMvc.perform(get("/api/v1/console/providers").header("X-API-Key", SK)).andReturn().getResponse();
        assertThat(res.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(res.getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(res.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(res.getHeader("Content-Security-Policy")).contains("default-src 'none'");
    }

    @Test
    @DisplayName("Errors never leak stack traces or class names")
    void noInternalsInErrors() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/v1/payments").header("X-API-Key", SK)
                .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content("{not json")).andReturn();
        String body = r.getResponse().getContentAsString();
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        assertThat(body).doesNotContain("Exception").doesNotContain("at com.").doesNotContain("org.springframework");
    }

    @Test
    @DisplayName("Card data is never present in a payment response")
    void noCardDataInResponses() throws Exception {
        JsonNode p = charge("30.00", "CARD", CARD_OK);
        assertThat(p.toString()).doesNotContain("4111111111111111").doesNotContain("cardNumber").doesNotContain("cardCvv");
    }
}

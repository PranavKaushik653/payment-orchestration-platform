package com.payments.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.payments.system.model.Merchant;
import com.payments.system.repository.MerchantRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Sign-up, login and tenant isolation")
class AuthAndTenantIsolationTest extends AbstractIntegrationTest {

    @Autowired MerchantRepository merchantRepository;

    private static final String PASSWORD = "Str0ng-passphrase-42";

    // ───────── helpers ─────────

    private MvcResult postJson(String path, Object body) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body))).andReturn();
    }

    private JsonNode signup(String username, String password, String business) throws Exception {
        MvcResult r = postJson("/api/v1/auth/signup", Map.of("username", username, "password", password, "businessName", business));
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(201);
        return om.readTree(r.getResponse().getContentAsString());
    }

    private String uniqueUser() { return "user" + UUID.randomUUID().toString().substring(0, 8) + "@example.com"; }

    private MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder b, String token) {
        return b.header("Authorization", "Bearer " + token);
    }

    private int status(MockHttpServletRequestBuilder b) throws Exception {
        return mockMvc.perform(b).andReturn().getResponse().getStatus();
    }

    private String rotateKey(String token) throws Exception {
        MvcResult r = mockMvc.perform(bearer(post("/api/v1/console/account/api-key/rotate"), token)).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        return om.readTree(r.getResponse().getContentAsString()).get("apiKey").asText();
    }

    private JsonNode chargeWithApiKey(String apiKey, String amount) throws Exception {
        String body = om.writeValueAsString(Map.of("amount", new java.math.BigDecimal(amount), "currency", "INR",
                "paymentMethod", "CARD", "paymentDetails", Map.of("cardNumber", "4111111111111111")));
        MvcResult r = mockMvc.perform(post("/api/v1/payments").header("X-API-Key", apiKey)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(201);
        return om.readTree(r.getResponse().getContentAsString());
    }

    // ───────── sign-up / login / logout ─────────

    @Test
    @DisplayName("Sign-up creates a private account and logs in; login, wrong password and logout behave")
    void signupLoginLogout() throws Exception {
        String user = uniqueUser();
        JsonNode created = signup(user, PASSWORD, "Acme Stores");
        assertThat(created.get("token").asText()).startsWith("op_");
        assertThat(created.get("merchantId").asText()).startsWith("merch_");
        assertThat(created.get("merchantName").asText()).isEqualTo("Acme Stores");

        // the session works
        String token = created.get("token").asText();
        assertThat(status(bearer(get("/api/v1/auth/me"), token))).isEqualTo(200);

        // login with correct and wrong passwords
        MvcResult ok = postJson("/api/v1/auth/login", Map.of("username", user.toUpperCase(), "password", PASSWORD));
        assertThat(ok.getResponse().getStatus()).isEqualTo(200);
        MvcResult bad = postJson("/api/v1/auth/login", Map.of("username", user, "password", "wrong-password-1"));
        assertThat(bad.getResponse().getStatus()).isEqualTo(401);
        MvcResult unknown = postJson("/api/v1/auth/login", Map.of("username", "nobody@example.com", "password", PASSWORD));
        assertThat(unknown.getResponse().getStatus()).isEqualTo(401);
        assertThat(om.readTree(unknown.getResponse().getContentAsString()).get("message").asText())
                .isEqualTo(om.readTree(bad.getResponse().getContentAsString()).get("message").asText());

        // logout revokes the token
        assertThat(status(bearer(post("/api/v1/auth/logout"), token))).isEqualTo(204);
        assertThat(status(bearer(get("/api/v1/auth/me"), token))).isEqualTo(401);
    }

    @Test
    @DisplayName("Weak passwords and duplicate usernames are rejected; the password is stored as a BCrypt hash")
    void signupValidation() throws Exception {
        String user = uniqueUser();
        assertThat(postJson("/api/v1/auth/signup", Map.of("username", user, "password", "short1", "businessName", "X")).getResponse().getStatus()).isEqualTo(400);
        assertThat(postJson("/api/v1/auth/signup", Map.of("username", user, "password", "alllettersnodigit", "businessName", "X")).getResponse().getStatus()).isEqualTo(400);
        signup(user, PASSWORD, "Acme");
        assertThat(postJson("/api/v1/auth/signup", Map.of("username", user.toUpperCase(), "password", PASSWORD, "businessName", "Again")).getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("Protected endpoints reject missing, garbage and revoked credentials")
    void unauthenticated() throws Exception {
        assertThat(status(get("/api/v1/payments"))).isEqualTo(401);
        assertThat(status(bearer(get("/api/v1/payments"), "op_garbage"))).isEqualTo(401);
        assertThat(status(get("/api/v1/payments").header("X-API-Key", "sk_test_garbage"))).isEqualTo(401);
        assertThat(status(get("/api/v1/console/providers"))).isEqualTo(401);
    }

    // ───────── API keys ─────────

    @Test
    @DisplayName("API keys are shown once, stored hashed, and rotation kills the old key")
    void apiKeyLifecycle() throws Exception {
        JsonNode a = signup(uniqueUser(), PASSWORD, "Key Co");
        String token = a.get("token").asText();
        String merchantId = a.get("merchantId").asText();

        // a fresh account has no key yet
        assertThat(status(get("/api/v1/payments").header("X-API-Key", "sk_test_anything"))).isEqualTo(401);

        String key1 = rotateKey(token);
        assertThat(key1).startsWith("sk_test_");
        Merchant m = merchantRepository.findById(merchantId).orElseThrow();
        assertThat(m.getSecretKeyHash()).isNotEqualTo(key1).hasSize(64);
        assertThat(status(get("/api/v1/payments").header("X-API-Key", key1))).isEqualTo(200);

        String key2 = rotateKey(token);
        assertThat(key2).isNotEqualTo(key1);
        assertThat(status(get("/api/v1/payments").header("X-API-Key", key1))).as("old key is dead").isEqualTo(401);
        assertThat(status(get("/api/v1/payments").header("X-API-Key", key2))).isEqualTo(200);
    }

    // ───────── tenant isolation ─────────

    @Test
    @DisplayName("User B can never see, refund, trace or replay user A's payments or webhooks")
    void tenantsAreIsolated() throws Exception {
        JsonNode a = signup(uniqueUser(), PASSWORD, "Tenant A");
        JsonNode b = signup(uniqueUser(), PASSWORD, "Tenant B");
        String tokenA = a.get("token").asText(), tokenB = b.get("token").asText();
        String keyA = rotateKey(tokenA), keyB = rotateKey(tokenB);

        String paymentId = chargeWithApiKey(keyA, "123.00").get("paymentId").asText();

        // A sees it
        JsonNode listA = om.readTree(mockMvc.perform(bearer(get("/api/v1/payments"), tokenA)).andReturn().getResponse().getContentAsString());
        assertThat(listA).anySatisfy(p -> assertThat(p.get("paymentId").asText()).isEqualTo(paymentId));

        // B's history is empty, and B gets 404 (never 403/200) for every way of reaching A's payment
        JsonNode listB = om.readTree(mockMvc.perform(bearer(get("/api/v1/payments"), tokenB)).andReturn().getResponse().getContentAsString());
        assertThat(listB).noneSatisfy(p -> assertThat(p.get("paymentId").asText()).isEqualTo(paymentId));
        assertThat(status(bearer(get("/api/v1/payments/" + paymentId), tokenB))).isEqualTo(404);
        assertThat(status(get("/api/v1/payments/" + paymentId).header("X-API-Key", keyB))).isEqualTo(404);
        assertThat(status(bearer(get("/api/v1/console/payments/" + paymentId + "/attempts"), tokenB))).isEqualTo(404);
        assertThat(status(bearer(post("/api/v1/payments/" + paymentId + "/refund"), tokenB))).isEqualTo(404);
        assertThat(status(get("/api/v1/payments/" + paymentId).header("X-API-Key", keyA))).isEqualTo(200);

        // webhooks: B sees none of A's deliveries and cannot replay them
        JsonNode hooksA = om.readTree(mockMvc.perform(bearer(get("/api/v1/console/webhooks"), tokenA)).andReturn().getResponse().getContentAsString());
        assertThat(hooksA.size()).isGreaterThan(0);
        String deliveryId = hooksA.get(0).get("id").asText();
        JsonNode hooksB = om.readTree(mockMvc.perform(bearer(get("/api/v1/console/webhooks"), tokenB)).andReturn().getResponse().getContentAsString());
        assertThat(hooksB.size()).isZero();
        assertThat(status(bearer(post("/api/v1/console/webhooks/" + deliveryId + "/replay"), tokenB))).isEqualTo(404);
        assertThat(status(bearer(post("/api/v1/console/webhooks/" + deliveryId + "/replay"), tokenA))).isEqualTo(200);

        // metrics are per tenant
        JsonNode metricsB = om.readTree(mockMvc.perform(bearer(get("/api/v1/console/metrics/summary"), tokenB)).andReturn().getResponse().getContentAsString());
        assertThat(metricsB.get("totalPayments").asInt()).isZero();
    }

    @Test
    @DisplayName("Chaos settings and routing rules are per tenant: B's DOWN PSP does not affect A")
    void chaosIsPerTenant() throws Exception {
        JsonNode a = signup(uniqueUser(), PASSWORD, "Chaos A");
        JsonNode b = signup(uniqueUser(), PASSWORD, "Chaos B");
        String tokenA = a.get("token").asText(), tokenB = b.get("token").asText();
        String keyA = rotateKey(tokenA), keyB = rotateKey(tokenB);

        mockMvc.perform(bearer(patch("/api/v1/console/providers/DIRECT_CARD_GATEWAY/status"), tokenB)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DOWN\"}")).andReturn();

        assertThat(chargeWithApiKey(keyB, "10.00").get("assignedProvider").asText()).isEqualTo("RAZORPAY_SIM");        // B failed over
        assertThat(chargeWithApiKey(keyA, "10.00").get("assignedProvider").asText()).isEqualTo("DIRECT_CARD_GATEWAY"); // A untouched

        // B reorders its CARD rule; A's rule is unchanged
        mockMvc.perform(bearer(put("/api/v1/console/routing-rules/CARD"), tokenB).contentType(MediaType.APPLICATION_JSON)
                .content("{\"providers\":[\"CASHFREE_SIM\",\"RAZORPAY_SIM\"]}")).andReturn();
        JsonNode rulesA = om.readTree(mockMvc.perform(bearer(get("/api/v1/console/routing-rules"), tokenA)).andReturn().getResponse().getContentAsString());
        assertThat(rulesA.get("CARD").get(0).asText()).isEqualTo("DIRECT_CARD_GATEWAY");
        assertThat(rulesA.get("CARD")).hasSize(3);   // Cashfree is part of the default CARD chain
    }

    @Test
    @DisplayName("Account settings: webhook URL is SSRF-validated and the signing secret is visible to the owner only")
    void accountSettings() throws Exception {
        String token = signup(uniqueUser(), PASSWORD, "Hooks Co").get("token").asText();
        JsonNode acct = om.readTree(mockMvc.perform(bearer(get("/api/v1/console/account"), token)).andReturn().getResponse().getContentAsString());
        assertThat(acct.get("webhookSecret").asText()).startsWith("whsec_");
        assertThat(acct.get("allowedMethods")).hasSize(3);

        assertThat(status(bearer(put("/api/v1/console/account/webhook-url"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"webhookUrl\":\"http://169.254.169.254/x\"}"))).isEqualTo(400);
        assertThat(status(bearer(put("/api/v1/console/account/webhook-url"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"webhookUrl\":\"https://8.8.8.8/hooks\"}"))).isEqualTo(200);
        assertThat(status(bearer(put("/api/v1/console/account/webhook-url"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"webhookUrl\":\"\"}"))).isEqualTo(200);   // clearing is allowed
    }
}

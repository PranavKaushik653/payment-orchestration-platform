package com.payments.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.system.enums.Provider;
import com.payments.system.provider.ProviderHealthRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public abstract class AbstractIntegrationTest {

    protected static final String SK = "sk_test_demo_secret";
    protected static final String MERCHANT_ID = "merch_demo_01";
    protected static final String WEBHOOK_SECRET = "whsec_test_demo_secret";

    // ───────────── Redis container: shared singleton, started lazily ─────────────

    private static GenericContainer<?> redisContainer;

    private static synchronized GenericContainer<?> redis() {
        if (redisContainer == null) {
            GenericContainer<?> c = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                    .withExposedPorts(6379);
            c.start();                    // Ryuk removes it when the JVM exits
            redisContainer = c;
        }
        return redisContainer;
    }

    /** Skips the whole class (instead of blowing up class-init) when Docker isn't available. */
    @BeforeAll
    static void requireDocker() {
        assumeTrue(DockerClientFactory.instance().isDockerAvailable(),
                "Docker is required for integration tests (Testcontainers Redis)");
    }

    @DynamicPropertySource
    static void redisProps(DynamicPropertyRegistry r) {
        r.add("spring.data.redis.host", () -> redis().getHost());
        r.add("spring.data.redis.port", () -> redis().getMappedPort(6379));
    }

    // ───────────── Wiring ─────────────

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper om;
    @Autowired protected StringRedisTemplate redisTemplate;
    @Autowired protected ProviderHealthRegistry health;
    @Autowired protected CircuitBreakerRegistry cbRegistry;

    /**
     * Wipes every Redis key (idempotency locks, provider health, routing rules) and resets all circuit
     * breakers. Redis defaults mean: all providers HEALTHY, default routing. Do NOT enable JUnit parallel
     * execution: all classes share one Redis. The DB is not cleared, so never reuse a fixed
     * Idempotency-Key across tests (payments.idempotency_key is unique).
     */
    @BeforeEach
    protected void resetSandboxState() {
        redisTemplate.execute((RedisCallback<Void>) con -> {
            con.serverCommands().flushAll();
            return null;
        });
        cbRegistry.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
    }

    // ───────────── Fixtures (built with Jackson, never string-concatenated) ─────────────

    private static final ObjectMapper FIXTURES = new ObjectMapper();

    protected static final JsonNode CARD_OK = card("4111111111111111");
    protected static final JsonNode CARD_DECLINE = card("4000000000000002");

    protected static JsonNode card(String number) {
        return FIXTURES.createObjectNode().put("cardNumber", number);
    }

    protected static JsonNode upi(String id) {
        return FIXTURES.createObjectNode().put("upiId", id);
    }

    protected static JsonNode wallet(String id) {
        return FIXTURES.createObjectNode().put("walletId", id);
    }

    // ───────────── Chaos ─────────────

    protected void setHealth(Provider provider, String status) throws Exception {
        mockMvc.perform(patch("/api/v1/console/providers/" + provider + "/status")
                        .header("X-API-Key", SK).contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of("status", status))))
                .andExpect(status().isOk());
    }

    // ───────────── Merchant direct charge ─────────────

    /** Asserts HTTP 200/201 and a non-empty body. */
    protected JsonNode charge(String amount, String method, JsonNode details) throws Exception {
        return chargeWithKey(UUID.randomUUID().toString(), amount, method, details);
    }

    protected JsonNode chargeWithKey(String key, String amount, String method, JsonNode details) throws Exception {
        return parseSuccess(chargeRaw(key, amount, method, details), "POST /api/v1/payments");
    }

    /** No status assertions: use for 4xx/5xx scenarios. */
    protected MvcResult chargeRaw(String key, String amount, String method, JsonNode details) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", new BigDecimal(amount));      // serialized as 100.00, not 1E+2
        body.put("currency", "INR");
        body.put("paymentMethod", method);
        body.put("paymentDetails", details);
        return mockMvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", SK).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body)))
                .andReturn();
    }

    // ───────────── Checkout session ─────────────

    protected String createSession(String amount) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", new BigDecimal(amount));
        body.put("currency", "INR");
        body.put("orderReference", "ord_" + UUID.randomUUID().toString().substring(0, 8));
        body.put("returnUrl", "https://example.com/return");
        MvcResult r = mockMvc.perform(post("/api/v1/checkout/sessions")
                        .header("X-API-Key", SK).contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn();
        return om.readTree(r.getResponse().getContentAsString()).get("sessionToken").asText();
    }

    /** Random Idempotency-Key. Asserts HTTP 200/201 and a non-empty body. */
    protected JsonNode payWithToken(String token, String method, JsonNode details) throws Exception {
        return payWithToken(token, UUID.randomUUID().toString(), method, details);
    }

    /** Explicit key, so retries/replays can be tested. Asserts HTTP 200/201 and a non-empty body. */
    protected JsonNode payWithToken(String token, String idempotencyKey, String method, JsonNode details) throws Exception {
        return parseSuccess(payWithTokenRaw(token, idempotencyKey, method, details),
                "POST /api/v1/checkout/sessions/{token}/pay");
    }

    /** No status assertions: use for 4xx/5xx scenarios. */
    protected MvcResult payWithTokenRaw(String token, String idempotencyKey, String method, JsonNode details) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("paymentMethod", method);
        body.put("paymentDetails", details);
        return mockMvc.perform(post("/api/v1/checkout/sessions/" + token + "/pay")
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body)))
                .andReturn();
    }

    // ───────────── Response handling ─────────────

    private JsonNode parseSuccess(MvcResult r, String what) throws Exception {
        int httpStatus = r.getResponse().getStatus();
        String body = r.getResponse().getContentAsString();
        assertThat(httpStatus).as("%s returned HTTP %s, body: %s", what, httpStatus, body).isIn(200, 201);
        assertThat(body).as("%s returned an empty body", what).isNotBlank();
        return om.readTree(body);
    }
}
package com.payments.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.payments.system.repository.PaymentAttemptRepository;
import com.payments.system.repository.PaymentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;

import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Concurrency & Idempotency")
class IdempotencyConcurrencyTest extends AbstractIntegrationTest {

    @Autowired PaymentRepository paymentRepository;
    @Autowired PaymentAttemptRepository attemptRepository;

    @Test
    @DisplayName("20 parallel requests with the same Idempotency-Key execute exactly one charge")
    void twentyParallelRequests_oneCharge() throws Exception {
        String key = "idem-" + UUID.randomUUID();
        String body = """
                {"amount": 100.00, "currency": "INR", "paymentMethod": "CARD",
                 "paymentDetails": {"cardNumber": "4111111111111111"}}
                """;
        int n = 20;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            futures.add(pool.submit(() -> {
                go.await();
                return mockMvc.perform(post("/api/v1/payments")
                        .header("X-API-Key", SK).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
            }));
        }
        go.countDown();

        Set<String> paymentIds = new HashSet<>();
        int replayed = 0;
        for (Future<MvcResult> f : futures) {
            MvcResult r = f.get(30, TimeUnit.SECONDS);
            assertThat(r.getResponse().getStatus()).isIn(200, 201);
            JsonNode j = om.readTree(r.getResponse().getContentAsString());
            assertThat(j.get("status").asText()).isEqualTo("SUCCEEDED");
            paymentIds.add(j.get("paymentId").asText());
            if (j.path("replayed").asBoolean()) replayed++;
        }
        pool.shutdown();

        assertThat(paymentIds).hasSize(1);
        assertThat(replayed).isEqualTo(n - 1);

        UUID id = UUID.fromString(paymentIds.iterator().next());
        assertThat(attemptRepository.countByPayment_Id(id)).as("provider was invoked once").isEqualTo(1);
        assertThat(paymentRepository.findAll().stream()
                .filter(p -> p.getIdempotencyKey().equals(MERCHANT_ID + ":" + key)).count()).isEqualTo(1);
    }
}

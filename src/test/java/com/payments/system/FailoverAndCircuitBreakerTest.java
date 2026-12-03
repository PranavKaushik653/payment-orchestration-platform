package com.payments.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.payments.system.enums.AttemptStatus;
import com.payments.system.enums.Provider;
import com.payments.system.model.PaymentAttempt;
import com.payments.system.provider.ProviderExecutor;
import com.payments.system.repository.PaymentAttemptRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Failover, Circuit Breaker & sandbox triggers")
class FailoverAndCircuitBreakerTest extends AbstractIntegrationTest {

    @Autowired PaymentAttemptRepository attemptRepository;

    private List<PaymentAttempt> attempts(JsonNode payment) {
        return attemptRepository.findByPayment_IdOrderByAttemptNumberAsc(UUID.fromString(payment.get("paymentId").asText()));
    }

    @Test
    @DisplayName("Primary PSP DOWN -> fallback succeeds, ledger has both attempts")
    void primaryDown_fallbackSucceeds() throws Exception {
        setHealth(Provider.DIRECT_CARD_GATEWAY, "DOWN");

        JsonNode p = charge("250.00", "CARD", CARD_OK);

        assertThat(p.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(p.get("assignedProvider").asText()).isEqualTo("RAZORPAY_SIM");
        List<PaymentAttempt> a = attempts(p);
        assertThat(a).hasSize(2);
        assertThat(a.get(0).getProviderName()).isEqualTo(Provider.DIRECT_CARD_GATEWAY);
        assertThat(a.get(0).getStatus()).isEqualTo(AttemptStatus.UNAVAILABLE);
        assertThat(a.get(0).getErrorCode()).isEqualTo("PROVIDER_DOWN");
        assertThat(a.get(1).getProviderName()).isEqualTo(Provider.RAZORPAY_SIM);
        assertThat(a.get(1).getStatus()).isEqualTo(AttemptStatus.SUCCEEDED);
        assertThat(a.get(1).getFallbackReason()).contains("DIRECT_CARD_GATEWAY");
    }

    @Test
    @DisplayName("Amount ending .99 forces a primary timeout and automatic failover")
    void amountEnding99_timesOutPrimary() throws Exception {
        JsonNode p = charge("499.99", "CARD", CARD_OK);

        assertThat(p.get("status").asText()).isEqualTo("SUCCEEDED");
        List<PaymentAttempt> a = attempts(p);
        assertThat(a).hasSize(2);
        assertThat(a.get(0).getStatus()).isEqualTo(AttemptStatus.TIMEOUT);
        assertThat(a.get(1).getStatus()).isEqualTo(AttemptStatus.SUCCEEDED);
        assertThat(a.get(1).getFallbackReason()).isNotBlank();
    }

    @Test
    @DisplayName("Card decline is final: FAILED/INSUFFICIENT_FUNDS with no failover")
    void declineDoesNotFailover() throws Exception {
        JsonNode p = charge("100.00", "CARD", CARD_DECLINE);

        assertThat(p.get("status").asText()).isEqualTo("FAILED");
        assertThat(p.get("errorCode").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(attempts(p)).hasSize(1);
    }

    @Test
    @DisplayName("UPI success@upi / fail@upi triggers")
    void upiTriggers() throws Exception {
        assertThat(charge("10.00", "UPI", upi("success@upi")).get("status").asText()).isEqualTo("SUCCEEDED");
        JsonNode failed = charge("10.00", "UPI", upi("fail@upi"));
        assertThat(failed.get("status").asText()).isEqualTo("FAILED");
        assertThat(failed.get("errorCode").asText()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    @DisplayName("Every provider in the CARD chain DOWN -> FAILED / ALL_PROVIDERS_UNAVAILABLE (3 attempts)")
    void allDown() throws Exception {
        setHealth(Provider.DIRECT_CARD_GATEWAY, "DOWN");
        setHealth(Provider.RAZORPAY_SIM, "DOWN");
        setHealth(Provider.CASHFREE_SIM, "DOWN");

        JsonNode p = charge("50.00", "CARD", CARD_OK);

        assertThat(p.get("status").asText()).isEqualTo("FAILED");
        assertThat(p.get("errorCode").asText()).isEqualTo("ALL_PROVIDERS_UNAVAILABLE");
        assertThat(attempts(p)).hasSize(3);
    }

    @Test
    @DisplayName("Two PSPs DOWN -> Cashfree (3rd in the CARD chain) still completes the payment")
    void cashfreeIsFinalFallbackForCards() throws Exception {
        setHealth(Provider.DIRECT_CARD_GATEWAY, "DOWN");
        setHealth(Provider.RAZORPAY_SIM, "DOWN");

        JsonNode p = charge("50.00", "CARD", CARD_OK);

        assertThat(p.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(p.get("assignedProvider").asText()).isEqualTo("CASHFREE_SIM");
        assertThat(attempts(p)).hasSize(3);
    }

    @Test
    @DisplayName("Repeated failures open the circuit; later attempts short-circuit with CIRCUIT_OPEN")
    void circuitOpens() throws Exception {
        setHealth(Provider.DIRECT_CARD_GATEWAY, "DOWN");
        for (int i = 0; i < 4; i++) charge("20.00", "CARD", CARD_OK);   // 2 calls each (retry) => 8 failures

        assertThat(cbRegistry.circuitBreaker(ProviderExecutor.breakerName(MERCHANT_ID, Provider.DIRECT_CARD_GATEWAY)).getState())
                .isEqualTo(CircuitBreaker.State.OPEN);

        JsonNode p = charge("20.00", "CARD", CARD_OK);
        assertThat(p.get("status").asText()).isEqualTo("SUCCEEDED");   // fallback still serves the payment
        assertThat(attempts(p).get(0).getErrorCode()).isEqualTo("CIRCUIT_OPEN");
    }
}
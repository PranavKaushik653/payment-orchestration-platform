package com.payments.system.security;

import com.payments.system.service.SandboxInstruments;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit tests: no Spring, no Docker. */
@DisplayName("Security unit tests")
class SecurityUnitTests {

    private final WebhookUrlValidator strict = new WebhookUrlValidator(false, false, List.of());

    @Test
    @DisplayName("SSRF: private, loopback, link-local, metadata and reserved targets are rejected")
    void blocksInternalTargets() {
        for (String url : List.of(
                "https://127.0.0.1/h", "https://localhost/h", "https://10.0.0.5/h", "https://172.16.4.4/h",
                "https://192.168.1.10/h", "https://169.254.169.254/latest/meta-data/", "https://[::1]/h",
                "https://[fd00::1]/h", "https://[::ffff:127.0.0.1]/h", "https://0.0.0.0/h", "https://100.64.1.1/h",
                "https://2130706433/h", "https://[64:ff9b::7f00:1]/h", "https://metadata.google.internal/h")) {
            assertThatThrownBy(() -> strict.validate(url)).as(url).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("SSRF: http, credentials in the URL, non-http schemes and empty values are rejected")
    void blocksBadShapes() {
        for (String url : List.of("http://8.8.8.8/h", "https://user:pw@8.8.8.8/h", "ftp://8.8.8.8/h",
                "javascript:alert(1)", "https:///nohost", "", "   ")) {
            assertThatThrownBy(() -> strict.validate(url)).as(url).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("SSRF: public https targets pass; the allowlist is enforced when configured")
    void allowsPublicAndHonoursAllowlist() {
        strict.validate("https://8.8.8.8/hook");
        strict.validate("https://1.1.1.1:8443/hooks/pay");
        new WebhookUrlValidator(true, true, List.of()).validate("http://localhost:9000/hook");   // dev profile
        assertThatThrownBy(() -> new WebhookUrlValidator(false, false, List.of("example.com")).validate("https://8.8.8.8/h"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("API keys: random, prefixed, hashed with SHA-256, hash never contains the key")
    void apiKeys() {
        String k1 = ApiKeys.newSecretKey();
        String k2 = ApiKeys.newSecretKey();
        assertThat(k1).startsWith("sk_test_").isNotEqualTo(k2).hasSizeGreaterThan(40);
        assertThat(ApiKeys.hash(k1)).hasSize(64).doesNotContain(k1).isEqualTo(ApiKeys.hash(k1)).isNotEqualTo(ApiKeys.hash(k2));
        assertThat(ApiKeys.prefix(k1)).hasSize(16);
        assertThat(ApiKeys.newMerchantId()).matches("merch_[0-9a-f]{12}");
    }

    @Test
    @DisplayName("Only well-known test cards are accepted (real card numbers are refused)")
    void testCardsOnly() {
        assertThat(SandboxInstruments.isTestCard("4111 1111 1111 1111")).isTrue();
        assertThat(SandboxInstruments.isTestCard("4000-0000-0000-0002")).isTrue();
        assertThat(SandboxInstruments.isTestCard("5105105105105100")).isFalse();
        assertThat(SandboxInstruments.isTestCard("4012888888881881")).isFalse();
        assertThat(SandboxInstruments.isTestCard(null)).isFalse();
    }

    @Test
    @DisplayName("Password policy")
    void passwordPolicy() {
        assertThat(PasswordPolicy.violation("alice", "short1")).contains("10 characters");
        assertThat(PasswordPolicy.violation("alice", "onlyletterspassword")).contains("letter and one digit");
        assertThat(PasswordPolicy.violation("alice", "1234567890123")).contains("letter and one digit");
        assertThat(PasswordPolicy.violation("alice", "Password1234")).contains("too common");
        assertThat(PasswordPolicy.violation("alice", "Blue-Harbor-Lantern-7")).isNull();
        assertThat(PasswordPolicy.violation("alice", "password123")).contains("too common");
        assertThat(PasswordPolicy.violation("alice", "xxalicexx12345")).contains("username");
        assertThat(PasswordPolicy.violation("alice", "correct-horse-battery-9")).isNull();
    }

    @Test
    @DisplayName("Prod safety rules flag every insecure setting")
    void prodSafetyRules() {
        assertThat(ProdSafetyRules.findProblems(false, "https://ui.pages.dev", false, false, false, true)).isEmpty();
        assertThat(ProdSafetyRules.findProblems(true, "", true, true, true, false)).hasSize(6);
    }
}

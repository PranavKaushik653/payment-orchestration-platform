package com.payments.system;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "app.ratelimit.enabled=true",
        "app.ratelimit.login-per-minute=3",
        "app.ratelimit.signup-per-hour=2"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Rate limiting")
class RateLimitTest extends AbstractIntegrationTest {

    private int login(String user) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + user + "\",\"password\":\"wrong-password-1\"}")).andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("Repeated logins from one client are throttled with HTTP 429")
    void loginIsThrottled() throws Exception {
        // limit is 3/min per IP; 10 attempts may straddle a minute boundary but can never all pass
        boolean throttled = false;
        for (int i = 0; i < 10; i++) {
            int s = login("someone" + i + "@example.com");
            if (s == 429) throttled = true; else assertThat(s).isEqualTo(401);
        }
        assertThat(throttled).isTrue();
    }

    @Test
    @DisplayName("Per-account lockout: 10 wrong passwords for one username trigger 429 even from different IPs")
    void perAccountLockout() throws Exception {
        boolean locked = false;
        for (int i = 0; i < 14; i++) {
            final String ip = "10.0.0." + (i + 1);                                                 // a different IP each time
            int s = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .with(r -> { r.setRemoteAddr(ip); return r; })
                            .content("{\"username\":\"victim@example.com\",\"password\":\"wrong-password-1\"}"))
                    .andReturn().getResponse().getStatus();
            if (s == 429) locked = true;
        }
        assertThat(locked).isTrue();
    }

    @Test
    @DisplayName("Sign-ups are throttled per IP")
    void signupIsThrottled() throws Exception {
        boolean throttled = false;
        for (int i = 0; i < 6; i++) {
            int s = mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"bulk" + i + System.nanoTime() + "@example.com\",\"password\":\"Str0ng-passphrase-42\",\"businessName\":\"B\"}"))
                    .andReturn().getResponse().getStatus();
            if (s == 429) throttled = true;
        }
        assertThat(throttled).isTrue();
    }
}

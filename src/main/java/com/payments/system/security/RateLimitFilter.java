package com.payments.system.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.regex.Pattern;

/**
 * Throttles the endpoints an anonymous caller can reach: sign-up, login, customer checkout and session creation.
 * Authenticated console traffic is not counted (it would only burn Redis commands).
 * The client IP comes from getRemoteAddr(); behind a proxy enable server.forward-headers-strategy=native.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Pattern PAY = Pattern.compile("^/api/v1/checkout/sessions/[^/]+/pay$");
    private static final Pattern CUSTOMER_READ = Pattern.compile("^/api/v1/checkout/sessions/[^/]+(/payment)?$");

    private final RateLimiter limiter;

    @Value("${app.ratelimit.enabled:true}")
    private boolean enabled;
    @Value("${app.ratelimit.login-per-minute:5}")
    private int loginLimit;
    @Value("${app.ratelimit.signup-per-hour:5}")
    private int signupLimit;
    @Value("${app.ratelimit.pay-per-minute:20}")
    private int payLimit;
    @Value("${app.ratelimit.session-create-per-minute:60}")
    private int sessionCreateLimit;
    @Value("${app.ratelimit.customer-read-per-minute:120}")
    private int customerReadLimit;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (enabled) {
            String path = req.getRequestURI();
            String method = req.getMethod();
            String bucket = null;
            int limit = 0;
            Duration window = Duration.ofMinutes(1);
            if ("POST".equals(method) && path.equals("/api/v1/auth/signup")) {
                bucket = "signup"; limit = signupLimit; window = Duration.ofHours(1);
            } else if ("POST".equals(method) && path.equals("/api/v1/auth/login")) {
                bucket = "login"; limit = loginLimit;
            } else if ("POST".equals(method) && PAY.matcher(path).matches()) {
                bucket = "pay"; limit = payLimit;
            } else if ("POST".equals(method) && path.equals("/api/v1/checkout/sessions")) {
                bucket = "session-create"; limit = sessionCreateLimit;
            } else if ("GET".equals(method) && CUSTOMER_READ.matcher(path).matches()) {
                bucket = "customer-read"; limit = customerReadLimit;
            }
            if (bucket != null && !limiter.tryAcquire(bucket, req.getRemoteAddr(), limit, window)) {
                res.setStatus(429);
                res.setHeader("Retry-After", String.valueOf(window.toSeconds()));
                res.setContentType("application/json");
                res.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Rate limit exceeded. Try again shortly.\"}");
                return;
            }
        }
        chain.doFilter(req, res);
    }
}

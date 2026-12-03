package com.payments.system.security;

import com.payments.system.model.CheckoutSession;
import com.payments.system.model.Merchant;
import com.payments.system.repository.CheckoutSessionRepository;
import com.payments.system.repository.MerchantRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

/**
 * Three credential types, three realms:
 *  - Customer realm  : /api/v1/checkout/sessions/{cs_test_...}/**  (the scoped, expiring token in the path)
 *  - Console realm   : Authorization: Bearer op_...  (login session held in Redis; used by the web console)
 *  - Merchant API    : X-API-Key: sk_test_...        (server-to-server; only the SHA-256 is stored)
 * Every authenticated request is bound to exactly one merchant; controllers only ever see that merchant.
 * A cs_ token presented anywhere in the merchant realm is rejected (403).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
@RequiredArgsConstructor
public class AuthFilter extends OncePerRequestFilter {

    public static final String ATTR_MERCHANT = "auth.merchant";
    public static final String ATTR_USERNAME = "auth.username";
    private static final String SESSIONS = "/api/v1/checkout/sessions";

    private final MerchantRepository merchants;
    private final CheckoutSessionRepository sessions;
    private final ConsoleSessionService consoleSessions;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {

        String path = req.getRequestURI();
        if (!path.startsWith("/api/v1/") || "OPTIONS".equalsIgnoreCase(req.getMethod())) {
            chain.doFilter(req, res);
            return;
        }

        // ── Customer realm ──
        if (path.startsWith(SESSIONS + "/")) {
            String rest = path.substring(SESSIONS.length() + 1);
            int slash = rest.indexOf('/');
            String token = slash < 0 ? rest : rest.substring(0, slash);
            Optional<CheckoutSession> session = token.startsWith("cs_test_")
                    ? sessions.findByToken(token) : Optional.empty();
            if (session.isEmpty() || session.get().getExpiresAt().isBefore(Instant.now())) {
                reject(res, 401, "Unauthorized", "Invalid or expired checkout session token.");
                return;
            }
            chain.doFilter(req, res);
            return;
        }

        // ── Public auth endpoints ──
        if ("POST".equals(req.getMethod()) && (path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/signup"))) {
            chain.doFilter(req, res);
            return;
        }

        // ── Console / Merchant API realm ──
        String presented = req.getHeader("X-API-Key");
        if (presented == null) {
            String bearer = req.getHeader("Authorization");
            if (bearer != null && bearer.startsWith("Bearer ")) presented = bearer.substring(7).trim();
        }
        if (presented == null || presented.isBlank()) {
            reject(res, 401, "Unauthorized", "Missing credentials.");
            return;
        }
        if (presented.startsWith("cs_")) {
            reject(res, 403, "Forbidden", "Checkout session tokens cannot access this resource.");
            return;
        }

        Optional<Merchant> merchant;
        String username = null;
        if (presented.startsWith("op_")) {
            Optional<ConsoleSessionService.Session> session = consoleSessions.resolve(presented);
            if (session.isEmpty()) {
                reject(res, 401, "Unauthorized", "Invalid or expired session. Please sign in again.");
                return;
            }
            username = session.get().username();
            merchant = merchants.findById(session.get().merchantId());
        } else {
            merchant = merchants.findBySecretKeyHash(ApiKeys.hash(presented));
        }
        if (merchant.isEmpty()) {
            reject(res, 401, "Unauthorized", "Invalid credentials.");
            return;
        }
        req.setAttribute(ATTR_MERCHANT, merchant.get());
        if (username != null) req.setAttribute(ATTR_USERNAME, username);
        chain.doFilter(req, res);
    }

    private void reject(HttpServletResponse res, int status, String error, String message) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write("{\"status\":" + status + ",\"error\":\"" + error + "\",\"message\":\"" + message + "\"}");
    }
}

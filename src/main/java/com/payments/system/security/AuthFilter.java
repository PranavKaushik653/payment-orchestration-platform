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
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

/**
 * Two realms:
 *  - Customer realm: /api/v1/checkout/sessions/{cs_test_...}/**  (token in path is the credential)
 *  - Merchant/Admin realm: everything else under /api/v1 needs X-API-Key (or Bearer sk_...).
 *    /api/v1/admin/** additionally requires an admin merchant.
 * A cs_ token presented anywhere in the merchant realm is rejected (403).
 */
@Component
@RequiredArgsConstructor
public class AuthFilter extends OncePerRequestFilter {

    public static final String ATTR_MERCHANT = "auth.merchant";
    private static final String SESSIONS = "/api/v1/checkout/sessions";

    private final MerchantRepository merchants;
    private final CheckoutSessionRepository sessions;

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

        // Built-in webhook receiver is public for POST (so external callers / internal HTTP can deliver)
        if (path.equals("/api/v1/sandbox/webhook-sink") && "POST".equals(req.getMethod())) {
            chain.doFilter(req, res);
            return;
        }

        // ── Merchant / Admin realm ──
        String presented = req.getHeader("X-API-Key");
        if (presented == null) {
            String bearer = req.getHeader("Authorization");
            if (bearer != null && bearer.startsWith("Bearer ")) presented = bearer.substring(7).trim();
        }
        if (presented == null || presented.isBlank()) {
            reject(res, 401, "Unauthorized", "Missing API key.");
            return;
        }
        if (presented.startsWith("cs_")) {
            reject(res, 403, "Forbidden", "Checkout session tokens cannot access this resource.");
            return;
        }
        Optional<Merchant> merchant = merchants.findBySecretKey(presented);
        if (merchant.isEmpty()) {
            reject(res, 401, "Unauthorized", "Invalid API key.");
            return;
        }
        if (path.startsWith("/api/v1/admin/") && !merchant.get().isAdmin()) {
            reject(res, 403, "Forbidden", "Admin privileges required.");
            return;
        }
        req.setAttribute(ATTR_MERCHANT, merchant.get());
        chain.doFilter(req, res);
    }

    private void reject(HttpServletResponse res, int status, String error, String message) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write("{\"status\":" + status + ",\"error\":\"" + error + "\",\"message\":\"" + message + "\"}");
    }
}
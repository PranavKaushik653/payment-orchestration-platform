package com.payments.system.controller;

import com.payments.system.dto.*;
import com.payments.system.model.Merchant;
import com.payments.system.security.AuthFilter;
import com.payments.system.service.CheckoutService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/checkout/sessions")
@RequiredArgsConstructor
public class CheckoutController {

    private final CheckoutService checkoutService;

    /** Merchant creates a session (X-API-Key). */
    @PostMapping
    public ResponseEntity<SessionResponse> create(
            @RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
            @Valid @RequestBody CreateSessionRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(checkoutService.create(merchant, req));
    }

    /** Customer-safe view. Authenticated by the cs_test_ token in the path. */
    @GetMapping("/{sessionToken}")
    public PublicSessionResponse get(@PathVariable String sessionToken) {
        return checkoutService.getPublic(sessionToken);
    }

    /** Customer-safe payment status poll endpoint for async flows like pending@upi. */
    @GetMapping("/{sessionToken}/payment")
    public PaymentResponse getPayment(@PathVariable String sessionToken) {
        return checkoutService.getPublicPayment(sessionToken);
    }

    @PostMapping("/{sessionToken}/pay")
    public ResponseEntity<PaymentResponse> pay(
            @PathVariable String sessionToken,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String legacyKey,
            @Valid @RequestBody PayRequest req) {
        PaymentResponse response = checkoutService.pay(sessionToken, PaymentController.resolveKey(key, legacyKey), req);
        return ResponseEntity.status(response.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(response);
    }
}

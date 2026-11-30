package com.payments.system.controller;

import com.payments.system.dto.CreatePaymentRequest;
import com.payments.system.dto.PaymentResponse;
import com.payments.system.dto.RefundRequest;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.PaymentStatus;
import com.payments.system.enums.Provider;
import com.payments.system.exception.PaymentExceptions.InvalidRequestException;
import com.payments.system.model.Merchant;
import com.payments.system.security.AuthFilter;
import com.payments.system.service.PaymentGatewayService;
import com.payments.system.service.RefundService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Merchant (server-to-server) API. Authenticated with X-API-Key. */
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentGatewayService gateway;
    private final RefundService refundService;

    @GetMapping
    public List<PaymentResponse> list(
            @RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @RequestParam(required = false) Provider provider,
            @RequestParam(required = false) String q) {
        return gateway.listPayments(merchant, status, paymentMethod, provider, q);
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> create(
            @RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String legacyKey,
            @Valid @RequestBody CreatePaymentRequest req) {

        PaymentResponse response = gateway.charge(new PaymentGatewayService.ChargeCommand(
                merchant, resolveKey(key, legacyKey), req.getAmount(), req.getCurrency(), req.getPaymentMethod(),
                req.getPaymentDetails(), null, req.getOrderReference(), null));
        return ResponseEntity.status(response.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse get(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                               @PathVariable UUID paymentId) {
        return gateway.getPayment(merchant, paymentId);
    }

    @PostMapping("/{paymentId}/refund")
    public PaymentResponse refund(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                                  @PathVariable UUID paymentId,
                                  @Valid @RequestBody(required = false) RefundRequest req) {
        return refundService.refund(merchant, paymentId, req);
    }

    static String resolveKey(String key, String legacyKey) {
        String k = key != null && !key.isBlank() ? key : legacyKey;
        if (k == null || k.isBlank()) throw new InvalidRequestException("Idempotency-Key header is required.");
        if (k.length() > 128) throw new InvalidRequestException("Idempotency-Key must be at most 128 characters.");
        return k;
    }
}
package com.payments.system.controller;

import com.payments.system.dto.*;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.Provider;
import com.payments.system.provider.ProviderConnector;
import com.payments.system.provider.ProviderHealthRegistry;
import com.payments.system.repository.PaymentAttemptRepository;
import com.payments.system.repository.WebhookDeliveryRepository;
import com.payments.system.routing.RoutingEngine;
import com.payments.system.service.MetricsService;
import com.payments.system.webhook.WebhookDispatcher;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Operator-only (admin API key). Chaos controls, routing rules, webhook replay, metrics. */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminController {

    private final RoutingEngine routingEngine;
    private final ProviderHealthRegistry healthRegistry;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final WebhookDeliveryRepository deliveryRepository;
    private final WebhookDispatcher webhookDispatcher;
    private final PaymentAttemptRepository attemptRepository;
    private final MetricsService metricsService;

    @GetMapping("/providers")
    public List<Map<String, Object>> providers() {
        return routingEngine.connectors().stream().map(this::describe).toList();
    }

    @PatchMapping("/providers/{provider}/status")
    public Map<String, Object> setStatus(@PathVariable Provider provider,
                                         @Valid @RequestBody ProviderStatusRequest req) {
        healthRegistry.set(provider, req.getStatus());
        return routingEngine.connectors().stream()
                .filter(c -> c.getProvider() == provider).findFirst().map(this::describe).orElseThrow();
    }

    @GetMapping("/routing-rules")
    public Map<PaymentMethod, List<Provider>> routingRules() {
        return routingEngine.allRules();
    }

    @PutMapping("/routing-rules/{method}")
    public Map<PaymentMethod, List<Provider>> updateRule(@PathVariable PaymentMethod method,
                                                         @Valid @RequestBody RoutingRuleRequest req) {
        routingEngine.setRule(method, req.getProviders());
        return routingEngine.allRules();
    }

    @GetMapping("/payments/{paymentId}/attempts")
    public List<AttemptResponse> attempts(@PathVariable UUID paymentId) {
        return attemptRepository.findByPayment_IdOrderByAttemptNumberAsc(paymentId)
                .stream().map(AttemptResponse::from).toList();
    }

    @GetMapping("/webhooks")
    public List<WebhookDeliveryResponse> webhooks() {
        return deliveryRepository.findTop100ByOrderByCreatedAtDesc().stream().map(WebhookDeliveryResponse::from).toList();
    }

    @PostMapping("/webhooks/{deliveryId}/replay")
    public WebhookDeliveryResponse replay(@PathVariable UUID deliveryId) {
        return WebhookDeliveryResponse.from(webhookDispatcher.replay(deliveryId));
    }

    @GetMapping("/metrics/summary")
    public Map<String, Object> metrics() {
        return metricsService.summary();
    }

    private Map<String, Object> describe(ProviderConnector c) {
        return Map.of(
                "provider", c.getProvider(),
                "status", healthRegistry.get(c.getProvider()),
                "supportedMethods", c.supportedMethods(),
                "circuitBreaker", circuitBreakerRegistry.circuitBreaker(c.getProvider().name()).getState().name());
    }
}
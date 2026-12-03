package com.payments.system.controller;

import com.payments.system.dto.*;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.Provider;
import com.payments.system.enums.ProviderHealthStatus;
import com.payments.system.exception.PaymentExceptions.NotFoundException;
import com.payments.system.model.Merchant;
import com.payments.system.provider.ProviderConnector;
import com.payments.system.provider.ProviderExecutor;
import com.payments.system.provider.ProviderHealthRegistry;
import com.payments.system.repository.PaymentAttemptRepository;
import com.payments.system.repository.PaymentRepository;
import com.payments.system.repository.WebhookDeliveryRepository;
import com.payments.system.routing.RoutingEngine;
import com.payments.system.security.AuthFilter;
import com.payments.system.service.MetricsService;
import com.payments.system.webhook.WebhookDispatcher;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Console API for the signed-in merchant. Every handler is scoped to the authenticated merchant:
 * sandbox chaos state, routing rules, circuit breakers, attempt ledger, webhooks and metrics are all per tenant.
 */
@RestController
@RequestMapping("/api/v1/console")
@RequiredArgsConstructor
public class ConsoleController {

    private final RoutingEngine routingEngine;
    private final ProviderHealthRegistry healthRegistry;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final WebhookDeliveryRepository deliveryRepository;
    private final WebhookDispatcher webhookDispatcher;
    private final PaymentAttemptRepository attemptRepository;
    private final PaymentRepository paymentRepository;
    private final MetricsService metricsService;

    @GetMapping("/providers")
    public List<Map<String, Object>> providers(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant) {
        Map<Provider, ProviderStats> stats = loadProviderStats(merchant.getId());
        return routingEngine.connectors().stream()
                .map(c -> describe(merchant.getId(), c, stats.get(c.getProvider())))
                .toList();
    }

    @PatchMapping("/providers/{provider}/status")
    public Map<String, Object> setStatus(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                                         @PathVariable Provider provider,
                                         @Valid @RequestBody ProviderStatusRequest req) {
        healthRegistry.set(merchant.getId(), provider, req.getStatus());
        if (req.getStatus() == ProviderHealthStatus.HEALTHY) {
            circuitBreakerRegistry.circuitBreaker(ProviderExecutor.breakerName(merchant.getId(), provider)).reset();
        }
        ProviderStats stats = loadProviderStats(merchant.getId()).get(provider);
        return routingEngine.connectors().stream()
                .filter(c -> c.getProvider() == provider)
                .findFirst()
                .map(c -> describe(merchant.getId(), c, stats))
                .orElseThrow();
    }

    @GetMapping("/routing-rules")
    public Map<PaymentMethod, List<Provider>> routingRules(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant) {
        return routingEngine.allRules(merchant.getId());
    }

    @PutMapping("/routing-rules/{method}")
    public Map<PaymentMethod, List<Provider>> updateRule(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                                                         @PathVariable PaymentMethod method,
                                                         @Valid @RequestBody RoutingRuleRequest req) {
        routingEngine.setRule(merchant.getId(), method, req.getProviders());
        return routingEngine.allRules(merchant.getId());
    }

    @GetMapping("/payments/{paymentId}/attempts")
    public List<AttemptResponse> attempts(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                                          @PathVariable UUID paymentId) {
        // 404 (not an empty list) for someone else's payment, so existence is never revealed
        paymentRepository.findByIdAndMerchantId(paymentId, merchant.getId())
                .orElseThrow(() -> new NotFoundException("Payment not found: " + paymentId));
        return attemptRepository.findByPayment_IdOrderByAttemptNumberAsc(paymentId)
                .stream().map(AttemptResponse::from).toList();
    }

    @GetMapping("/webhooks")
    public List<WebhookDeliveryResponse> webhooks(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant) {
        return deliveryRepository.findTop100ByMerchantIdOrderByCreatedAtDesc(merchant.getId())
                .stream().map(WebhookDeliveryResponse::from).toList();
    }

    @PostMapping("/webhooks/{deliveryId}/replay")
    public WebhookDeliveryResponse replay(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                                          @PathVariable UUID deliveryId) {
        return WebhookDeliveryResponse.from(webhookDispatcher.replay(deliveryId, merchant.getId()));
    }

    @GetMapping("/metrics/summary")
    public Map<String, Object> metrics(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant) {
        return metricsService.summary(merchant.getId());
    }

    private record ProviderStats(long totalAttempts, double successRate, double avgLatencyMs) {}

    private Map<Provider, ProviderStats> loadProviderStats(String merchantId) {
        Map<Provider, ProviderStats> map = new EnumMap<>(Provider.class);
        for (Object[] row : attemptRepository.statsByProvider(merchantId)) {
            Provider p = (Provider) row[0];
            long total = ((Number) row[1]).longValue();
            long succeeded = row[2] == null ? 0L : ((Number) row[2]).longValue();
            double avgLat = row[3] == null ? 0.0 : ((Number) row[3]).doubleValue();
            double rate = total == 0 ? 1.0 : (double) succeeded / total;
            map.put(p, new ProviderStats(total, rate, Math.round(avgLat * 10.0) / 10.0));
        }
        return map;
    }

    private Map<String, Object> describe(String merchantId, ProviderConnector c, ProviderStats stats) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("provider", c.getProvider());
        out.put("status", healthRegistry.get(merchantId, c.getProvider()));
        out.put("supportedMethods", c.supportedMethods());
        out.put("circuitBreaker", circuitBreakerRegistry
                .circuitBreaker(ProviderExecutor.breakerName(merchantId, c.getProvider())).getState().name());
        out.put("totalAttempts", stats == null ? 0L : stats.totalAttempts());
        out.put("successRate", stats == null ? null : stats.successRate());
        out.put("avgLatencyMs", stats == null ? null : stats.avgLatencyMs());
        return out;
    }
}

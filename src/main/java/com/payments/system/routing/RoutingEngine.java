package com.payments.system.routing;

import com.payments.system.enums.PaymentMethod;
import com.payments.system.enums.Provider;
import com.payments.system.exception.PaymentExceptions.InvalidRequestException;
import com.payments.system.provider.ProviderConnector;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@Slf4j
public class RoutingEngine {

    private static final String PREFIX = "routing:rule:";

    /** Priority lists: first = primary, rest = fallbacks. Overridable at runtime via Redis. */
    private static final Map<PaymentMethod, List<Provider>> DEFAULTS = Map.of(
            PaymentMethod.CARD, List.of(Provider.DIRECT_CARD_GATEWAY, Provider.RAZORPAY_SIM),
            PaymentMethod.UPI, List.of(Provider.RAZORPAY_SIM, Provider.CASHFREE_SIM),
            PaymentMethod.WALLET, List.of(Provider.CASHFREE_SIM, Provider.RAZORPAY_SIM));

    private final Map<Provider, ProviderConnector> registry;
    private final StringRedisTemplate redis;

    public RoutingEngine(List<ProviderConnector> connectors, StringRedisTemplate redis) {
        this.registry = connectors.stream()
                .collect(Collectors.toMap(ProviderConnector::getProvider, Function.identity()));
        this.redis = redis;
        log.info("RoutingEngine initialized with providers: {}", registry.keySet());
    }

    /** Ordered connector chain for a payment method (primary first). */
    public List<ProviderConnector> route(PaymentMethod method) {
        return getRule(method).stream()
                .map(registry::get)
                .filter(Objects::nonNull)
                .filter(c -> c.supports(method))
                .toList();
    }

    public List<Provider> getRule(PaymentMethod method) {
        String v = redis.opsForValue().get(PREFIX + method.name());
        if (v == null || v.isBlank()) return DEFAULTS.get(method);
        return Arrays.stream(v.split(",")).map(String::trim).map(Provider::valueOf).toList();
    }

    public Map<PaymentMethod, List<Provider>> allRules() {
        Map<PaymentMethod, List<Provider>> out = new EnumMap<>(PaymentMethod.class);
        for (PaymentMethod m : PaymentMethod.values()) out.put(m, getRule(m));
        return out;
    }

    public void setRule(PaymentMethod method, List<Provider> providers) {
        if (providers == null || providers.isEmpty() || new HashSet<>(providers).size() != providers.size()) {
            throw new InvalidRequestException("providers must be a non-empty list without duplicates");
        }
        for (Provider p : providers) {
            ProviderConnector c = registry.get(p);
            if (c == null || !c.supports(method)) {
                throw new InvalidRequestException(p + " does not support " + method);
            }
        }
        redis.opsForValue().set(PREFIX + method.name(),
                providers.stream().map(Provider::name).collect(Collectors.joining(",")));
    }

    public List<ProviderConnector> connectors() {
        return registry.values().stream().sorted(Comparator.comparing(ProviderConnector::getProvider)).toList();
    }
}
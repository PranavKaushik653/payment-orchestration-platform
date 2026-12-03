package com.payments.system.provider;

import com.payments.system.enums.Provider;
import com.payments.system.enums.ProviderHealthStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Sandbox chaos state, scoped per merchant so one tenant's experiments never affect another's. */
@Component
@RequiredArgsConstructor
public class ProviderHealthRegistry {

    private static final String PREFIX = "provider:health:";
    private final StringRedisTemplate redis;

    public ProviderHealthStatus get(String merchantId, Provider provider) {
        String v = redis.opsForValue().get(key(merchantId, provider));
        return v == null ? ProviderHealthStatus.HEALTHY : ProviderHealthStatus.valueOf(v);
    }

    public void set(String merchantId, Provider provider, ProviderHealthStatus status) {
        redis.opsForValue().set(key(merchantId, provider), status.name());
    }

    private String key(String merchantId, Provider provider) {
        return PREFIX + merchantId + ":" + provider.name();
    }
}

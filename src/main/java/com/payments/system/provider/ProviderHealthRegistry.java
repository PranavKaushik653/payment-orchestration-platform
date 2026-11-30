package com.payments.system.provider;

import com.payments.system.enums.Provider;
import com.payments.system.enums.ProviderHealthStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProviderHealthRegistry {

    private static final String PREFIX = "provider:health:";
    private final StringRedisTemplate redis;

    public ProviderHealthStatus get(Provider provider) {
        String v = redis.opsForValue().get(PREFIX + provider.name());
        return v == null ? ProviderHealthStatus.HEALTHY : ProviderHealthStatus.valueOf(v);
    }

    public void set(Provider provider, ProviderHealthStatus status) {
        redis.opsForValue().set(PREFIX + provider.name(), status.name());
    }
}
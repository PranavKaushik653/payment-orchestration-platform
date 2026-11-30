package com.payments.system.idempotency;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Atomic idempotency via SET NX. The value is "IN_PROGRESS" while the winner executes,
 * then replaced with the payment id. Losers poll until the value becomes a payment id.
 */

@Component
@RequiredArgsConstructor
@Slf4j
public class IdempotencyStore {

    public static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String KEY_PREFIX = "idempotency:payment:";
    private static final Duration LOCK_TTL = Duration.ofSeconds(120);

    private final StringRedisTemplate redisTemplate;

    @Value("${payment.idempotency.ttl-seconds:86400}")
    private long ttlSeconds;

    /** @return true if this caller won the right to execute. */
    public boolean tryAcquire(String key) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(buildKey(key), IN_PROGRESS, LOCK_TTL));
    }

    public Optional<String> get(String key) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(buildKey(key)));
    }

    public void complete(String key, String paymentId) {
        redisTemplate.opsForValue().set(buildKey(key), paymentId, Duration.ofSeconds(ttlSeconds));
    }

    public void release(String key) {
        redisTemplate.delete(buildKey(key));
    }

    public boolean exists(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(buildKey(key)));
    }

    private String buildKey(String key) {
        return KEY_PREFIX + key;
    }
}
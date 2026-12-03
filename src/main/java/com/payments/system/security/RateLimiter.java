package com.payments.system.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Fixed-window counter in Redis. INCR + EXPIRE run in one Lua script so a key can never be left without a TTL. */
@Component
@RequiredArgsConstructor
@Slf4j
public class RateLimiter {

    private static final DefaultRedisScript<Long> INCR_WITH_TTL = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                    + "return c",
            Long.class);

    private final StringRedisTemplate redis;

    /** @return true if the request is within the limit. Fails open (with a warning) if Redis is unreachable. */
    public boolean tryAcquire(String bucket, String subject, int limit, Duration window) {
        long windowSeconds = Math.max(1, window.toSeconds());
        long slot = Instant.now().getEpochSecond() / windowSeconds;
        String key = "rl:" + bucket + ":" + subject + ":" + slot;
        try {
            Long count = redis.execute(INCR_WITH_TTL, List.of(key), String.valueOf(windowSeconds + 5));
            return count == null || count <= limit;
        } catch (Exception e) {
            log.warn("Rate limiter unavailable ({}); allowing request", e.getMessage());
            return true;
        }
    }
}

package com.payments.system.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/** Opaque console session tokens held in Redis. Only the SHA-256 of a token is used as the Redis key. */
@Service
@RequiredArgsConstructor
public class ConsoleSessionService {

    public record Session(String username, String merchantId) {}

    public record IssuedToken(String token, Instant expiresAt) {}

    private static final String PREFIX = "console:session:";

    private final StringRedisTemplate redis;

    @Value("${app.auth.session-ttl-minutes:480}")
    private long ttlMinutes;

    public IssuedToken create(Session session) {
        String token = ApiKeys.randomToken("op_", 32);
        Instant expires = Instant.now().plus(ttlMinutes, ChronoUnit.MINUTES);
        redis.opsForValue().set(key(token), session.username() + "|" + session.merchantId(), Duration.ofMinutes(ttlMinutes));
        return new IssuedToken(token, expires);
    }

    public Optional<Session> resolve(String token) {
        String value = redis.opsForValue().get(key(token));
        if (value == null) return Optional.empty();
        String[] parts = value.split("\\|");
        if (parts.length != 2) return Optional.empty();
        return Optional.of(new Session(parts[0], parts[1]));
    }

    public void revoke(String token) {
        redis.delete(key(token));
    }

    private String key(String token) {
        return PREFIX + ApiKeys.hash(token);
    }
}

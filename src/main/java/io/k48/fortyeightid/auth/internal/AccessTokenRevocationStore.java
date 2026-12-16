package io.k48.fortyeightid.auth.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Remembers, per user, the moment their sessions were revoked (suspension,
 * deletion, password change or reset), so access tokens issued before it are
 * refused at once instead of staying valid until they expire. The Redis key
 * lives as long as an access token, after which every older token has expired
 * anyway.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class AccessTokenRevocationStore {

    static final String PREFIX = "access_revoked_before:";

    private final StringRedisTemplate redisTemplate;
    private final JwtConfig jwtConfig;

    void revokeIssuedBefore(UUID userId, Instant instant) {
        var ttl = Duration.ofSeconds(Math.max(jwtConfig.getAccessTokenExpiry(), 1) + 60);
        try {
            redisTemplate.opsForValue().set(PREFIX + userId, Long.toString(instant.getEpochSecond()), ttl);
        } catch (RuntimeException ex) {
            log.warn("Could not record access token revocation for user {}: {}", userId, ex.getMessage());
        }
    }

    /**
     * True when the token was issued in a second before the user's last revocation.
     * Fails open (returns false) when Redis is unavailable, like the rate limiter.
     */
    boolean isRevoked(String userId, Instant issuedAt) {
        if (userId == null || issuedAt == null) return false;
        try {
            var value = redisTemplate.opsForValue().get(PREFIX + userId);
            return value != null && issuedAt.getEpochSecond() < Long.parseLong(value);
        } catch (RuntimeException ex) {
            log.warn("Could not check access token revocation: {}", ex.getMessage());
            return false;
        }
    }
}

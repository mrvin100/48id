package io.k48.fortyeightid.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class AccessTokenRevocationStoreTest {

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private AccessTokenRevocationStore store;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
        var config = new JwtConfig();
        config.setAccessTokenExpiry(900);
        store = new AccessTokenRevocationStore(redis, config);
    }

    @Test
    void remembersTheRevocationForAsLongAsAnAccessTokenLives() {
        var at = Instant.parse("2026-12-16T12:00:00Z");
        store.revokeIssuedBefore(userId, at);
        verify(values).set(eq("access_revoked_before:" + userId),
                eq(Long.toString(at.getEpochSecond())), eq(Duration.ofSeconds(960)));
    }

    @Test
    void refusesTokensIssuedBeforeTheRevocationOnly() {
        var revokedAt = Instant.parse("2026-12-16T12:00:00Z");
        when(values.get("access_revoked_before:" + userId)).thenReturn(Long.toString(revokedAt.getEpochSecond()));

        assertThat(store.isRevoked(userId.toString(), revokedAt.minusSeconds(60))).isTrue();
        assertThat(store.isRevoked(userId.toString(), revokedAt.plusSeconds(1))).isFalse();
    }

    @Test
    void acceptsTokensWhenNothingWasRevoked() {
        assertThat(store.isRevoked(userId.toString(), Instant.now())).isFalse();
    }

    @Test
    void failsOpenWhenRedisIsDown() {
        when(values.get(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        assertThat(store.isRevoked(userId.toString(), Instant.now())).isFalse();
    }
}

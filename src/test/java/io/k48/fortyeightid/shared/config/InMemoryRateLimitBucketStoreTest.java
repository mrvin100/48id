package io.k48.fortyeightid.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InMemoryRateLimitBucketStoreTest {

    private final RateLimitConfig config = new RateLimitConfig();

    @Test
    void sameKeyReturnsTheSameBucket() {
        var store = new InMemoryRateLimitBucketStore();
        var first = store.resolve("ip:1", config.globalIpRateLimit());
        first.tryConsume(10);

        assertThat(store.resolve("ip:1", config.globalIpRateLimit()).getAvailableTokens()).isEqualTo(90);
    }

    @Test
    void storeIsBoundedAgainstAFloodOfKeys() {
        var store = new InMemoryRateLimitBucketStore();
        for (int i = 0; i <= InMemoryRateLimitBucketStore.MAX_KEYS; i++) {
            store.resolve("login:K48-B1-" + i, config.loginRateLimit());
        }
        assertThat(store.size()).isLessThanOrEqualTo(InMemoryRateLimitBucketStore.MAX_KEYS);
    }
}

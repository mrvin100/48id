package io.k48.fortyeightid.shared.config;

import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ClientSideConfig;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisConnectionDetails;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chooses where rate-limit buckets live, with {@code fortyeightid.rate-limit.store}:
 * {@code redis} (default, shared by all instances) or {@code memory} (one JVM only).
 */
@Configuration(proxyBeanMethods = false)
class RateLimitStoreConfig {

    /** Longest refill period among the configured limits (forgot-password: 1 hour). */
    private static final Duration MAX_REFILL_PERIOD = Duration.ofHours(1);

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "fortyeightid.rate-limit.store", havingValue = "redis", matchIfMissing = true)
    static class RedisStore {

        @Bean(destroyMethod = "shutdown")
        RedisClient rateLimitRedisClient(RedisConnectionDetails details, RedisProperties properties) {
            var standalone = details.getStandalone();
            if (standalone == null) {
                throw new IllegalStateException(
                        "Rate limiting needs a standalone Redis server; set fortyeightid.rate-limit.store=memory "
                                + "to keep limits in memory instead");
            }
            var uri = RedisURI.builder()
                    .withHost(standalone.getHost())
                    .withPort(standalone.getPort())
                    .withDatabase(standalone.getDatabase())
                    .withSsl(properties.getSsl().isEnabled());
            if (properties.getTimeout() != null) {
                uri.withTimeout(properties.getTimeout());
            }
            if (details.getPassword() != null && !details.getPassword().isEmpty()) {
                if (details.getUsername() != null && !details.getUsername().isEmpty()) {
                    uri.withAuthentication(details.getUsername(), details.getPassword());
                } else {
                    uri.withPassword(details.getPassword().toCharArray());
                }
            }
            return RedisClient.create(uri.build());
        }

        @Bean(destroyMethod = "close")
        StatefulRedisConnection<String, byte[]> rateLimitRedisConnection(RedisClient rateLimitRedisClient) {
            return rateLimitRedisClient.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE));
        }

        @Bean
        RateLimitBucketStore redisRateLimitBucketStore(StatefulRedisConnection<String, byte[]> rateLimitRedisConnection) {
            var proxyManager = LettuceBasedProxyManager.builderFor(rateLimitRedisConnection)
                    .withClientSideConfig(ClientSideConfig.getDefault().withExpirationAfterWriteStrategy(
                            ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(MAX_REFILL_PERIOD)))
                    .build();
            return new RedisRateLimitBucketStore(proxyManager);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "fortyeightid.rate-limit.store", havingValue = "memory")
    static class MemoryStore {

        @Bean
        RateLimitBucketStore inMemoryRateLimitBucketStore() {
            return new InMemoryRateLimitBucketStore();
        }
    }
}

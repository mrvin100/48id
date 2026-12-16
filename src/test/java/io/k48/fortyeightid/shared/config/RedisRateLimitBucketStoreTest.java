package io.k48.fortyeightid.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class RedisRateLimitBucketStoreTest {

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    private static RedisClient client;
    private static StatefulRedisConnection<String, byte[]> connectionA;
    private static StatefulRedisConnection<String, byte[]> connectionB;

    private final RateLimitConfig config = new RateLimitConfig();

    @BeforeAll
    static void connect() {
        client = RedisClient.create(RedisURI.create(REDIS.getHost(), REDIS.getMappedPort(6379)));
        var codec = RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE);
        connectionA = client.connect(codec);
        connectionB = client.connect(codec);
    }

    @AfterAll
    static void close() {
        connectionA.close();
        connectionB.close();
        client.shutdown();
    }

    private static RedisRateLimitBucketStore storeOn(StatefulRedisConnection<String, byte[]> connection) {
        return new RedisRateLimitBucketStore(LettuceBasedProxyManager.builderFor(connection)
                .withClientSideConfig(ClientSideConfig.getDefault().withExpirationAfterWriteStrategy(
                            ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofHours(1))))
                .build());
    }

    @Test
    void twoInstancesShareTheSameLimit() {
        // Two stores on separate connections stand for two 48ID instances.
        var instanceA = storeOn(connectionA);
        var instanceB = storeOn(connectionB);

        for (int i = 0; i < 3; i++) {
            assertThat(instanceA.resolve("login:K48-B9-1", config.loginRateLimit()).tryConsume(1)).isTrue();
        }
        for (int i = 0; i < 2; i++) {
            assertThat(instanceB.resolve("login:K48-B9-1", config.loginRateLimit()).tryConsume(1)).isTrue();
        }

        assertThat(instanceA.resolve("login:K48-B9-1", config.loginRateLimit()).tryConsume(1)).isFalse();
        assertThat(instanceB.resolve("login:K48-B9-2", config.loginRateLimit()).tryConsume(1)).isTrue();
    }

    @Test
    void bucketsAreStoredWithAnExpiry() {
        storeOn(connectionA).resolve("ip:203.0.113.9", config.globalIpRateLimit()).tryConsume(1);

        Long ttl = connectionA.sync().pttl(RedisRateLimitBucketStore.KEY_PREFIX + "ip:203.0.113.9");
        assertThat(ttl).isPositive();
    }
}

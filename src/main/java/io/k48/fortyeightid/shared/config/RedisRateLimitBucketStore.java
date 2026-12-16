package io.k48.fortyeightid.shared.config;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.proxy.ProxyManager;

/**
 * Keeps buckets in Redis so that every 48ID instance shares the same limits.
 */
public class RedisRateLimitBucketStore implements RateLimitBucketStore {

    static final String KEY_PREFIX = "rate-limit:";

    private final ProxyManager<String> proxyManager;

    public RedisRateLimitBucketStore(ProxyManager<String> proxyManager) {
        this.proxyManager = proxyManager;
    }

    @Override
    public Bucket resolve(String key, BucketConfiguration configuration) {
        return proxyManager.builder().build(KEY_PREFIX + key, () -> configuration);
    }
}

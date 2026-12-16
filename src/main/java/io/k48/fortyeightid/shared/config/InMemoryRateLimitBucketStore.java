package io.k48.fortyeightid.shared.config;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps buckets in this JVM only. Meant for local development and tests:
 * every instance enforces its own limits.
 *
 * <p>The map is cleared once it holds {@link #MAX_KEYS} keys, so a flood of
 * distinct keys cannot exhaust memory. Clearing resets every bucket, which is
 * acceptable for a single-instance fallback.
 */
public class InMemoryRateLimitBucketStore implements RateLimitBucketStore {

    static final int MAX_KEYS = 50_000;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    public Bucket resolve(String key, BucketConfiguration configuration) {
        if (buckets.size() >= MAX_KEYS && !buckets.containsKey(key)) {
            buckets.clear();
        }
        return buckets.computeIfAbsent(key, k -> {
            var builder = Bucket.builder();
            for (var bandwidth : configuration.getBandwidths()) {
                builder.addLimit(bandwidth);
            }
            return builder.build();
        });
    }

    int size() {
        return buckets.size();
    }
}

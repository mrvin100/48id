package io.k48.fortyeightid.shared.config;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;

/**
 * Resolves the token bucket that holds the state of one rate-limit key.
 */
public interface RateLimitBucketStore {

    Bucket resolve(String key, BucketConfiguration configuration);
}

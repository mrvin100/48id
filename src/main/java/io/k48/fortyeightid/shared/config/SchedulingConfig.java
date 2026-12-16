package io.k48.fortyeightid.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on the daily housekeeping jobs (expired token cleanup, audit retention).
 * Set {@code fortyeightid.scheduling.enabled=false} to switch them off, e.g. in tests.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "fortyeightid.scheduling.enabled", havingValue = "true", matchIfMissing = true)
class SchedulingConfig {
}

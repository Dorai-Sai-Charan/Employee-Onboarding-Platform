package com.eop.gateway.ratelimit;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * In-memory Bucket4j setup for {@link RateLimitFilter}. This is a demo project, so a
 * single reasonable default (~100 requests/minute per user+endpoint) is used everywhere
 * rather than per-route tuning.
 */
@Configuration
public class Bucket4jConfig {

    private static final int CAPACITY_PER_MINUTE = 100;

    /** Keyed by "{X-User-Id}:{path}" - see RateLimitFilter. */
    @Bean
    public ConcurrentHashMap<String, Bucket> bucketCache() {
        return new ConcurrentHashMap<>();
    }

    @Bean
    public Supplier<Bucket> newBucketSupplier() {
        return () -> Bucket.builder()
                .addLimit(Bandwidth.classic(CAPACITY_PER_MINUTE, Refill.greedy(CAPACITY_PER_MINUTE, Duration.ofMinutes(1))))
                .build();
    }
}

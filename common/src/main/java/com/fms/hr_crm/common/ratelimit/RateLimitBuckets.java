package com.fms.hr_crm.common.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Token buckets per key (usually endpoint and client address), in memory and dropped when idle: limits hold for one
 * app instance. Each rate-limiting filter keeps its own.
 */
public class RateLimitBuckets {

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(1))
            .maximumSize(100_000)
            .build();

    /** Takes one request from the key's bucket. @return 0 when allowed, else the seconds to wait */
    public long tryConsume(String key, RateLimit limit) {
        var probe = buckets.get(key + "|" + limit, k -> newBucket(limit)).tryConsumeAndReturnRemaining(1);
        return probe.isConsumed() ? 0 : Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1);
    }

    /** Answers 429 with {@code Retry-After} and a JSON error. */
    public static void reject(HttpServletResponse response, long waitSeconds) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(waitSeconds));
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"Too many requests. Please wait " + waitSeconds
                + " seconds and try again.\"}");
    }

    private static Bucket newBucket(RateLimit limit) {
        return Bucket.builder()
                .addLimit(Bandwidth.builder().capacity(limit.requests())
                        .refillGreedy(limit.requests(), limit.period()).build())
                .build();
    }
}

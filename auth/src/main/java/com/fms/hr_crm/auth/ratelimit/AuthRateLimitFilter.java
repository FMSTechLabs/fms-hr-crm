package com.fms.hr_crm.auth.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Limits how often one client address may call the public auth endpoints (D7): guessing passwords, flooding
 * inboxes with reset emails, or trying link tokens. Over the limit the answer is 429 with {@code Retry-After}.
 * Buckets live in memory and are dropped when idle, so this holds for a single app instance.
 */
@Component
@Slf4j
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final Map<String, RateLimitProperties.Limit> limitsByPath;
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(1))
            .maximumSize(100_000)
            .build();

    public AuthRateLimitFilter(RateLimitProperties properties) {
        this.properties = properties;
        this.limitsByPath = Map.of(
                "/auth/login", properties.login(),
                "/auth/refresh", properties.refresh(),
                "/auth/password/forgot", properties.emailLinks(),
                "/auth/email/verification", properties.emailLinks(),
                "/auth/password/reset", properties.linkTokens(),
                "/auth/email/verify", properties.linkTokens(),
                "/auth/invitations/preview", properties.linkTokens(),
                "/auth/invitations/accept", properties.linkTokens());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled() || !"POST".equals(request.getMethod())
                || !limitsByPath.containsKey(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var path = request.getRequestURI();
        var limit = limitsByPath.get(path);
        // remote address honours X-Forwarded-For from the hosting proxy (server.forward-headers-strategy)
        var key = limit + "|" + path + "|" + request.getRemoteAddr();
        var bucket = buckets.get(key, k -> newBucket(limit));
        var probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            chain.doFilter(request, response);
            return;
        }
        long waitSeconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1);
        log.warn("Rate limit reached for {} from {}", path, request.getRemoteAddr());
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(waitSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"Too many requests. Please wait " + waitSeconds
                + " seconds and try again.\"}");
    }

    private static Bucket newBucket(RateLimitProperties.Limit limit) {
        return Bucket.builder()
                .addLimit(Bandwidth.builder().capacity(limit.requests())
                        .refillGreedy(limit.requests(), limit.period()).build())
                .build();
    }
}

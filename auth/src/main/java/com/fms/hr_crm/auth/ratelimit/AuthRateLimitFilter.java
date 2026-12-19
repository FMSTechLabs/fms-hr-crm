package com.fms.hr_crm.auth.ratelimit;

import com.fms.hr_crm.common.ratelimit.RateLimit;
import com.fms.hr_crm.common.ratelimit.RateLimitBuckets;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

/**
 * Limits how often one client address may call the public auth endpoints (D7): guessing passwords, flooding
 * inboxes with reset emails, or trying link tokens. Over the limit the answer is 429 with {@code Retry-After}.
 * Buckets live in memory and are dropped when idle, so this holds for a single app instance.
 */
@Component
@Slf4j
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final Map<String, RateLimit> limitsByPath;
    private final RateLimitBuckets buckets = new RateLimitBuckets();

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
        long wait = buckets.tryConsume(path + "|" + request.getRemoteAddr(), limit);
        if (wait == 0) {
            chain.doFilter(request, response);
            return;
        }
        log.warn("Rate limit reached for {} from {}", path, request.getRemoteAddr());
        RateLimitBuckets.reject(response, wait);
    }
}

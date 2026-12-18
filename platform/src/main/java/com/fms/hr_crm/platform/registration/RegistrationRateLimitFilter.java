package com.fms.hr_crm.platform.registration;

import com.fms.hr_crm.common.ratelimit.RateLimit;
import com.fms.hr_crm.common.ratelimit.RateLimitBuckets;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Limits how often one client address may register a new agency, against automated sign-ups. Over the limit the
 * answer is 429 with {@code Retry-After}.
 */
@Component
@Slf4j
public class RegistrationRateLimitFilter extends OncePerRequestFilter {

    static final String REGISTER_PATH = "/api/public/register";

    private final boolean enabled;
    private final RateLimit limit;
    private final RateLimitBuckets buckets = new RateLimitBuckets();

    public RegistrationRateLimitFilter(@Value("${app.rate-limit.enabled:true}") boolean enabled,
                                       RegistrationRateLimitProperties properties) {
        this.enabled = enabled;
        this.limit = new RateLimit(properties.requests(), properties.period());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !"POST".equals(request.getMethod()) || !REGISTER_PATH.equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long wait = buckets.tryConsume(REGISTER_PATH + "|" + request.getRemoteAddr(), limit);
        if (wait == 0) {
            chain.doFilter(request, response);
            return;
        }
        log.warn("Sign-up rate limit reached from {}", request.getRemoteAddr());
        RateLimitBuckets.reject(response, wait);
    }
}

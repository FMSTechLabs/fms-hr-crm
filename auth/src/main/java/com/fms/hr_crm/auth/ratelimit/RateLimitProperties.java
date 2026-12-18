package com.fms.hr_crm.auth.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code app.rate-limit.*}: requests per client address to the public auth endpoints (in memory; one app instance).
 *
 * @param login       {@code /auth/login}
 * @param refresh     {@code /auth/refresh}
 * @param emailLinks  endpoints that send email: forgot password, send verification
 * @param linkTokens  endpoints that take a token from an email: reset, verify, invitation preview and accept
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        @DefaultValue("true") boolean enabled,
        Limit login,
        Limit refresh,
        Limit emailLinks,
        Limit linkTokens) {

    public RateLimitProperties {
        login = login != null ? login : new Limit(10, Duration.ofMinutes(1));
        refresh = refresh != null ? refresh : new Limit(30, Duration.ofMinutes(1));
        emailLinks = emailLinks != null ? emailLinks : new Limit(5, Duration.ofMinutes(15));
        linkTokens = linkTokens != null ? linkTokens : new Limit(20, Duration.ofMinutes(15));
    }

    /** {@code requests} per {@code period}, refilled gradually. */
    public record Limit(int requests, Duration period) {}
}

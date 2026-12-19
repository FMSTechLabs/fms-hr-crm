package com.fms.hr_crm.app.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Supplier;

/**
 * Lets a metrics scraper read /actuator/prometheus and /actuator/metrics with {@code Authorization: Bearer <token>},
 * the token being the METRICS_TOKEN environment variable. Without a token set, nobody can read metrics.
 */
@Component
public class MetricsTokenAuthorization implements AuthorizationManager<RequestAuthorizationContext> {

    private final byte[] token;

    public MetricsTokenAuthorization(@Value("${app.metrics.token:}") String token) {
        this.token = token == null || token.isBlank() ? null : ("Bearer " + token.strip()).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        var header = context.getRequest().getHeader("Authorization");
        boolean ok = token != null && header != null && MessageDigest.isEqual(token, header.getBytes(StandardCharsets.UTF_8));
        return new AuthorizationDecision(ok);
    }
}

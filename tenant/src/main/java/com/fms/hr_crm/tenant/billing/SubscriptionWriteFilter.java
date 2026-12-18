package com.fms.hr_crm.tenant.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.common.api.platform.SubscriptionAccessApi;
import com.fms.hr_crm.tenant.security.TenantUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * Makes a tenant read-only while its subscription is suspended or expired: changes are refused with 402 and the
 * reason, except where the customer pays, manages their account or their own login. Reading is never blocked, and
 * nothing is deleted. Added to the tenant security chain after authentication (not a servlet filter of its own).
 */
@RequiredArgsConstructor
@Slf4j
public class SubscriptionWriteFilter extends OncePerRequestFilter {

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final List<String> ALWAYS_OPEN = List.of("/api/tenant/billing", "/api/tenant/account",
            "/api/tenant/me", "/api/tenant/voice/webhooks");

    private final SubscriptionAccessApi accessApi;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var path = request.getRequestURI();
        return READ_METHODS.contains(request.getMethod()) || ALWAYS_OPEN.stream().anyMatch(path::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof TenantUser user && user.getTenantId() != null) {
            var access = accessApi.access(user.getTenantId());
            if (!access.writable()) {
                log.info("Change refused for tenant {} ({}): {} {}", user.getTenantId(), access.status(),
                        request.getMethod(), request.getRequestURI());
                var body = new LinkedHashMap<String, Object>();
                body.put("status", HttpStatus.PAYMENT_REQUIRED.value());
                body.put("error", "SUBSCRIPTION_READ_ONLY");
                body.put("message", access.message());
                response.setStatus(HttpStatus.PAYMENT_REQUIRED.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                objectMapper.writeValue(response.getOutputStream(), body);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}

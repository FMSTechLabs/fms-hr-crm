package com.fms.hr_crm.notification.security;

import com.fms.hr_crm.common.security.AccessTokenVerifier;
import com.fms.hr_crm.common.security.Authorities;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Checks the bearer token (signature, expiry, live session) and signs the request in as a verified token
 * principal (common {@code VerifiedToken}). The inbox is keyed by the token's user and organisation, never by request parameters.
 */
@Component
@RequiredArgsConstructor
public class NotificationAuthFilter extends OncePerRequestFilter {

    private final AccessTokenVerifier verifier;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        verifier.verify(request).ifPresent(token -> SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(token, null, Authorities.forRole(token.role()))));
        chain.doFilter(request, response);
    }
}

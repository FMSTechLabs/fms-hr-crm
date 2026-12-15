package com.fms.hr_crm.lead.security;

import com.fms.hr_crm.common.security.AccessTokenVerifier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Checks the bearer token with {@link AccessTokenVerifier} (signature, expiry and a live session) and puts a
 * {@link UserPrincipal} (userId, tenantId, email, role) into the security context. Rejected tokens leave the
 * request unauthenticated, so protected endpoints answer 401.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private final AccessTokenVerifier accessTokenVerifier;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        accessTokenVerifier.verify(request.getHeader("Authorization")).ifPresent(token -> {
            var principal = new UserPrincipal(token.userId(), token.tenantId(), token.email(),
                    List.of(new SimpleGrantedAuthority("ROLE_" + token.role())));
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        });
        chain.doFilter(request, response);
    }
}

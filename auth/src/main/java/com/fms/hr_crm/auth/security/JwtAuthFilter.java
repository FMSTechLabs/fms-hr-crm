package com.fms.hr_crm.auth.security;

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
 * Checks the bearer token with {@link AccessTokenVerifier} (signature, expiry, live session, active user, membership
 * and tenant) and puts the user's email in the security context as the principal.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private final AccessTokenVerifier accessTokenVerifier;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            accessTokenVerifier.verify(request).ifPresent(token -> {
                var authentication = new UsernamePasswordAuthenticationToken(
                        token.email(), null, List.of(new SimpleGrantedAuthority("ROLE_" + token.role())));
                authentication.setDetails(token);   // user id and session id, for "my sessions"
                SecurityContextHolder.getContext().setAuthentication(authentication);
                log.debug("Authenticated {} ({}) from JWT", token.email(), token.role());
            });
        }
        filterChain.doFilter(request, response);
    }
}

package com.fms.hr_crm.platform.security;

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
 * Checks the {@code Authorization: Bearer <token>} header with {@link AccessTokenVerifier} (signature, expiry and a
 * live session) and stores a {@link ContextUser} in the {@link SecurityContextHolder}, so controllers can use
 * {@code @AuthenticationPrincipal ContextUser currentUser}. A rejected token leaves the request unauthenticated.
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
            var contextUser = new ContextUser(token.userId(), token.email(), token.role(), token.tenantId(), token.userType());
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    contextUser, null, List.of(new SimpleGrantedAuthority("ROLE_" + contextUser.getRole()))));
            log.debug("Authenticated request for {} ({})", contextUser.getEmail(), contextUser.getRole());
        });
        chain.doFilter(request, response);
    }
}

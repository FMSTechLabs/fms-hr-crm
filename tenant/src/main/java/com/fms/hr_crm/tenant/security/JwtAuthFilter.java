package com.fms.hr_crm.tenant.security;

import com.fms.hr_crm.common.security.AccessTokenVerifier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import com.fms.hr_crm.common.security.Authorities;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Checks the bearer token with {@link AccessTokenVerifier} (signature, expiry and a live session) and stores a
 * {@link TenantUser} principal with the user's permissions (role narrowed by any custom role) as authorities. The tenant id always comes from the verified token, never from the request.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private final AccessTokenVerifier accessTokenVerifier;
    private final TenantAccessResolver accessResolver;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        accessTokenVerifier.verify(request).ifPresent(token -> {
            var access = token.tenantId() != null
                    ? accessResolver.resolve(token.tenantId(), token.userId(), token.role())
                    : null;
            var contextUser = new TenantUser(token.userId(), token.email(), token.role(), token.tenantId(),
                    token.userType(), access);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    contextUser, null, Authorities.of(token.role(), contextUser.getPermissions())));
            log.debug("Authenticated: {} ({})", contextUser.getEmail(), contextUser.getRole());
        });
        chain.doFilter(request, response);
    }
}

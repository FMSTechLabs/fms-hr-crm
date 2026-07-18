package com.fms.hr_crm.platform.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Reads the {@code Authorization: Bearer <token>} header on every request,
 * validates the JWT, builds a {@link ContextUser} from the claims, and stores it
 * in the {@link SecurityContextHolder} so controllers can use
 * {@code @AuthenticationPrincipal ContextUser currentUser}.
 */
@Component
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private final SecretKey secretKey;

    public JwtAuthFilter(@Value("${jwt.secret}") String base64Secret) {
        this.secretKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        var authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            var token = authHeader.substring(7);
            try {
                Claims claims = Jwts.parser()
                        .verifyWith(secretKey)
                        .build()
                        .parseSignedClaims(token)
                        .getPayload();

                var userIdStr   = claims.get("userId",   String.class);
                var tenantIdStr = claims.get("tenantId", String.class);
                var contextUser = new ContextUser(
                        userIdStr   != null ? UUID.fromString(userIdStr)   : null,
                        claims.getSubject(),                        // email
                        claims.get("role",     String.class),
                        tenantIdStr != null ? UUID.fromString(tenantIdStr) : null,
                        claims.get("userType", String.class)
                );

                var authentication = new UsernamePasswordAuthenticationToken(
                        contextUser,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + contextUser.getRole()))
                );

                SecurityContextHolder.getContext().setAuthentication(authentication);
                log.debug("Authenticated request for {} ({})", contextUser.getEmail(), contextUser.getRole());

            } catch (Exception e) {
                log.debug("JWT validation failed — {}: {}", e.getClass().getSimpleName(), e.getMessage());
                // Leave SecurityContext empty; security config will reject the request
            }
        }

        chain.doFilter(request, response);
    }
}

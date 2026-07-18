package com.fms.hr_crm.tenant.security;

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
            try {
                Claims claims = Jwts.parser()
                        .verifyWith(secretKey)
                        .build()
                        .parseSignedClaims(authHeader.substring(7))
                        .getPayload();

                var userIdStr   = claims.get("userId",   String.class);
                var tenantIdStr = claims.get("tenantId", String.class);
                var contextUser = new TenantUser(
                        userIdStr   != null ? UUID.fromString(userIdStr)   : null,
                        claims.getSubject(),
                        claims.get("role",     String.class),
                        tenantIdStr != null ? UUID.fromString(tenantIdStr) : null,
                        claims.get("userType", String.class)
                );

                var auth = new UsernamePasswordAuthenticationToken(
                        contextUser, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + contextUser.getRole()))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
                log.debug("Authenticated: {} ({})", contextUser.getEmail(), contextUser.getRole());
            } catch (Exception e) {
                log.debug("JWT validation failed: {}", e.getMessage());
            }
        }
        chain.doFilter(request, response);
    }
}

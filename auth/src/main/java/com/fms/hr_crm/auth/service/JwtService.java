package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserSession;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;

/**
 * Issues and validates JWT access tokens.
 * Secret must be a Base64-encoded key of at least 256 bits.
 *
 * <p>Claims included in every token:
 * <ul>
 *   <li>{@code sub}      — user's email</li>
 *   <li>{@code userId}   — database id</li>
 *   <li>{@code role}     — e.g. PLATFORM_OWNER, RECRUITER</li>
 *   <li>{@code tenantId} — null for PLATFORM users</li>
 *   <li>{@code userType} — PLATFORM | TENANT</li>
 *   <li>{@code sid}      — login session id (revoking the session ends access)</li>
 *   <li>{@code mid}      — tenant membership id; absent for PLATFORM users</li>
 * </ul>
 */
@Service
@Slf4j
public class JwtService {

    private final SecretKey secretKey;
    private final long expirationMs;

    public JwtService(
            @Value("${auth.jwt.secret}") String secret,
            @Value("${auth.jwt.expiration-ms:900000}") long expirationMs) {
        this.secretKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.expirationMs = expirationMs;
        log.info("JwtService initialised — token TTL {}ms", expirationMs);
    }

    public String generateToken(User user, UserSession session) {
        return generateToken(user, session, null);
    }

    /** The role and tenant come from the session's membership when there is one: the organisation it works in. */
    public String generateToken(User user, UserSession session, com.fms.hr_crm.auth.entity.TenantMembership membership) {
        log.debug("Generating JWT for {} (session {})", user.getEmail(), session.getId());
        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getId())
                .claim("role", (membership != null ? membership.getRole() : user.getRole()).name())
                .claim("tenantId", membership != null ? membership.getTenantId() : user.getTenantId())
                .claim("userType", user.getUserType().name())
                .claim("sid", session.getId())
                .claim("mid", session.getMembershipId())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(secretKey)
                .compact();
    }

    public Claims validateToken(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** Returns the email (JWT subject) from a token without full validation overhead. */
    public String extractEmail(String token) {
        return validateToken(token).getSubject();
    }

    public long getExpirationMs() {
        return expirationMs;
    }
}

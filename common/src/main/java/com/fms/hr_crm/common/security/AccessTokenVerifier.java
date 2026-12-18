package com.fms.hr_crm.common.security;

import com.fms.hr_crm.common.api.auth.SessionAccessApi;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Optional;
import java.util.UUID;

/**
 * Checks a bearer access token for every module's security filter: valid signature, not expired, carries a
 * session id, and that session may still be used ({@link SessionAccessApi}). The JWT alone is never enough,
 * so a suspended user, a suspended tenant or a logged-out session loses access on the next request.
 */
@Component
@Slf4j
public class AccessTokenVerifier {

    private static final String BEARER = "Bearer ";

    private final SecretKey secretKey;
    private final SessionAccessApi sessionAccessApi;

    public AccessTokenVerifier(@Value("${jwt.secret}") String base64Secret, SessionAccessApi sessionAccessApi) {
        this.secretKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
        this.sessionAccessApi = sessionAccessApi;
    }

    /**
     * Verifies the request's {@code Authorization} header and, when it grants access, stores the result on the request
     * under {@link VerifiedToken#REQUEST_ATTRIBUTE} for later filters (tenant context).
     */
    public Optional<VerifiedToken> verify(HttpServletRequest request) {
        var token = verify(request.getHeader("Authorization"));
        token.ifPresent(t -> request.setAttribute(VerifiedToken.REQUEST_ATTRIBUTE, t));
        return token;
    }

    /** The verified claims of an {@code Authorization} header value, or empty if it doesn't grant access. */
    public Optional<VerifiedToken> verify(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER)) {
            return Optional.empty();
        }
        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(secretKey).build()
                    .parseSignedClaims(authorizationHeader.substring(BEARER.length()))
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Access token rejected: {}", e.getMessage());
            return Optional.empty();
        }
        var sessionId = uuid(claims, "sid");
        if (sessionId == null) {
            log.debug("Access token for {} has no session; rejected", claims.getSubject());
            return Optional.empty();
        }
        if (!sessionAccessApi.isAccessAllowed(sessionId)) {
            log.debug("Session {} of {} no longer grants access", sessionId, claims.getSubject());
            return Optional.empty();
        }
        return Optional.of(new VerifiedToken(
                claims.getSubject(),
                uuid(claims, "userId"),
                claims.get("role", String.class),
                uuid(claims, "tenantId"),
                claims.get("userType", String.class),
                sessionId,
                uuid(claims, "mid")));
    }

    private static UUID uuid(Claims claims, String name) {
        var value = claims.get(name, String.class);
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

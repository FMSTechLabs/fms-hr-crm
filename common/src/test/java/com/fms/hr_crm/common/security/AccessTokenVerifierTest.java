package com.fms.hr_crm.common.security;

import com.fms.hr_crm.common.api.auth.SessionAccessApi;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AccessTokenVerifierTest {

    // Test-only key, not used anywhere else
    private static final String SECRET = "dGVzdC1vbmx5LWtleS1mb3ItYWNjZXNzLXRva2VuLXZlcmlmaWVyLXRlc3RzLTEyMzQ=";

    private final SessionAccessApi sessions = mock(SessionAccessApi.class);
    private final AccessTokenVerifier verifier = new AccessTokenVerifier(SECRET, sessions);
    private final UUID sessionId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
    private final UUID membershipId = UUID.randomUUID();

    private String bearer(String secret, UUID sid, long expiresInMs) {
        var builder = Jwts.builder()
                .subject("agent@a.local")
                .claim("userId", userId.toString())
                .claim("role", "TENANT_AGENT")
                .claim("tenantId", tenantId.toString())
                .claim("userType", "TENANT")
                .claim("mid", membershipId.toString())
                .expiration(new Date(System.currentTimeMillis() + expiresInMs));
        if (sid != null) builder.claim("sid", sid.toString());
        return "Bearer " + builder.signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret))).compact();
    }

    @Test
    void validTokenWithALiveSessionIsAccepted() {
        when(sessions.isAccessAllowed(sessionId)).thenReturn(true);

        var token = verifier.verify(bearer(SECRET, sessionId, 60_000)).orElseThrow();

        assertThat(token).isEqualTo(new VerifiedToken("agent@a.local", userId, "TENANT_AGENT", tenantId, "TENANT",
                sessionId, membershipId));
    }

    @Test
    void verifyingARequestStoresTheTokenForTheTenantFilter() {
        when(sessions.isAccessAllowed(sessionId)).thenReturn(true);
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.addHeader("Authorization", bearer(SECRET, sessionId, 60_000));

        var token = verifier.verify(request).orElseThrow();

        assertThat(request.getAttribute(VerifiedToken.REQUEST_ATTRIBUTE)).isEqualTo(token);
    }

    @Test
    void aRefusedRequestStoresNothing() {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.addHeader("Authorization", bearer(SECRET, null, 60_000));
        assertThat(verifier.verify(request)).isEmpty();
        assertThat(request.getAttribute(VerifiedToken.REQUEST_ATTRIBUTE)).isNull();
    }

    @Test
    void endedSessionIsRefused() {
        when(sessions.isAccessAllowed(sessionId)).thenReturn(false);
        assertThat(verifier.verify(bearer(SECRET, sessionId, 60_000))).isEmpty();
    }

    @Test
    void tokenWithoutASessionIsRefused() {
        assertThat(verifier.verify(bearer(SECRET, null, 60_000))).isEmpty();
        verifyNoInteractions(sessions);
    }

    @Test
    void expiredTokenIsRefused() {
        assertThat(verifier.verify(bearer(SECRET, sessionId, -1_000))).isEmpty();
        verifyNoInteractions(sessions);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRefused() {
        var otherKey = "b3RoZXIta2V5LW9ubHktZm9yLXRlc3RzLWFjY2Vzcy10b2tlbi12ZXJpZmllci01Njc4";
        assertThat(verifier.verify(bearer(otherKey, sessionId, 60_000))).isEmpty();
        verify(sessions, never()).isAccessAllowed(any());
    }

    @Test
    void missingOrMalformedHeaderIsRefused() {
        assertThat(verifier.verify((String) null)).isEmpty();
        assertThat(verifier.verify("Basic abc")).isEmpty();
        assertThat(verifier.verify("Bearer not-a-jwt")).isEmpty();
    }
}

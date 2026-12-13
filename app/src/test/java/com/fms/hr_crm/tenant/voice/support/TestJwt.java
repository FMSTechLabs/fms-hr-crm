package com.fms.hr_crm.tenant.voice.support;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import java.util.Date;
import java.util.UUID;

/** Issues real HS256 tokens signed with the dev JWT secret, exactly as the auth module does. */
public final class TestJwt {

    private static final String DEV_SECRET = "dGhpcy1pcy1hLXZlcnktc2VjdXJlLXNlY3JldC1rZXktZm9yLWhyLWNybS1zeXN0ZW0tMjAyNg==";

    private TestJwt() {}

    public static String bearer(String role, UUID tenantId) {
        return bearer(role, tenantId, UUID.randomUUID());
    }

    public static String bearer(String role, UUID tenantId, UUID userId) {
        var token = Jwts.builder()
                .subject(role.toLowerCase() + "@test.local")
                .claim("userId", userId.toString())
                .claim("role", role)
                .claim("tenantId", tenantId.toString())
                .claim("userType", "TENANT")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 600_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(DEV_SECRET)))
                .compact();
        return "Bearer " + token;
    }
}

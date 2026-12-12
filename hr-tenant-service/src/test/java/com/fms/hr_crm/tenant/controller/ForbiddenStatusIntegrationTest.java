package com.fms.hr_crm.tenant.controller;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs on a real port: a wrong-role request must answer 403, not 401
 * (Tomcat re-dispatches errors to /error, which MockMvc does not do).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class ForbiddenStatusIntegrationTest {

    @LocalServerPort int port;
    @Value("${jwt.secret}") String secret;

    @Test
    void agentCallingAdminApiGets403() throws Exception {
        var token = Jwts.builder()
                .subject("agent@test.local")
                .claim("userId", UUID.randomUUID().toString())
                .claim("role", "TENANT_AGENT")
                .claim("tenantId", UUID.randomUUID().toString())
                .claim("userType", "TENANT")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret)))
                .compact();
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/tenant/admin/users"))
                .header("Authorization", "Bearer " + token).GET().build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding());
        assertThat(response.statusCode()).isEqualTo(403);
    }
}

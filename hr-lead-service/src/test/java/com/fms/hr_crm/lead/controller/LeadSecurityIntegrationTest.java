package com.fms.hr_crm.lead.controller;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Date;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "registry.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LeadSecurityIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Value("${jwt.secret}") String secret;

    private String token(String role, UUID tenantId) {
        return "Bearer " + Jwts.builder()
                .subject("user@test.local")
                .claim("userId", UUID.randomUUID().toString())
                .claim("role", role)
                .claim("tenantId", tenantId.toString())
                .claim("userType", "TENANT")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret)))
                .compact();
    }

    @Test
    void noTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/leads")).andExpect(status().isUnauthorized());
    }

    @Test
    void leadsAreScopedToTheTokenTenant() throws Exception {
        var tenantA = UUID.randomUUID();
        mockMvc.perform(post("/api/leads").header("Authorization", token("TENANT_AGENT", tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Candidate\",\"phone\":\"+911234\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/leads").header("Authorization", token("TENANT_VIEWER", tenantA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/leads").header("Authorization", token("TENANT_VIEWER", UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void viewerCannotCreateLeads() throws Exception {
        mockMvc.perform(post("/api/leads").header("Authorization", token("TENANT_VIEWER", UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Candidate\",\"phone\":\"+915555\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyAdminsOnboardRecruiters() throws Exception {
        mockMvc.perform(post("/api/recruiters").header("Authorization", token("TENANT_AGENT", UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"R\",\"email\":\"r@test.local\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void dashboardUsesTheTokenTenant() throws Exception {
        mockMvc.perform(get("/api/dashboard/stats").header("Authorization", token("TENANT_ADMIN", UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLeads").value(0));
    }
}

package com.fms.hr_crm.tenant.controller;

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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class TenantRoleSecurityIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Value("${jwt.secret}") String secret;

    private final UUID tenantId = UUID.randomUUID();

    private String token(String role) {
        return "Bearer " + Jwts.builder()
                .subject(role.toLowerCase() + "@test.local")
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
        mockMvc.perform(get("/api/tenant/agent/leads")).andExpect(status().isUnauthorized());
    }

    @Test
    void agentCannotUseAdminApi() throws Exception {
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", token("TENANT_AGENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerCannotUseAgentApi() throws Exception {
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", token("TENANT_VIEWER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerCanReadViewerApi() throws Exception {
        mockMvc.perform(get("/api/tenant/viewer/leads").header("Authorization", token("TENANT_VIEWER")))
                .andExpect(status().isOk());
    }

    @Test
    void adminCanListAllLeads() throws Exception {
        mockMvc.perform(get("/api/tenant/admin/leads").header("Authorization", token("TENANT_ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void agentCreatesLeadWithoutStatus() throws Exception {
        mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", token("TENANT_AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Test\",\"phone\":\"999\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"));
    }

    @Test
    void platformUserCannotUseTenantApi() throws Exception {
        mockMvc.perform(get("/api/tenant/viewer/leads").header("Authorization", token("PLATFORM_ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalProvisioningCreatesAdminProfile() throws Exception {
        mockMvc.perform(post("/internal/tenant-users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"authUserId\":\"" + UUID.randomUUID()
                                + "\",\"email\":\"first@test.local\",\"firstName\":\"F\",\"lastName\":\"A\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", token("TENANT_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("first@test.local"));
    }
}

package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.api.tenant.TenantUserApi;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.annotation.Import;
import com.fms.hr_crm.support.TestAccess;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class TenantRoleSecurityIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired TenantUserApi tenantUserApi;
    @Autowired TestAccess access;

    private UUID tenantId;

    @BeforeEach
    void newTenant() {
        tenantId = access.newTenant();
    }

    private String token(String role) {
        return role.startsWith("PLATFORM_") ? access.platformUser(role).bearer() : access.bearer(role, tenantId);
    }

    @Test
    void noTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/tenant/agent/leads")).andExpect(status().isUnauthorized());
    }

    @Test
    void agentCannotUseAdminApi() throws Exception {
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", token("SALES_AGENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewerCannotChangeAnythingThroughTheAgentApi() throws Exception {
        mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", token("TENANT_VIEWER"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"X\",\"phone\":\"1\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/tenant/agent/deals/" + java.util.UUID.randomUUID())
                        .header("Authorization", token("TENANT_VIEWER"))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{}"))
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
        mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", token("SALES_AGENT"))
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
    void provisioningFromPlatformCreatesAdminProfile() throws Exception {
        tenantUserApi.provisionTenantUser(new ProvisionTenantUserRequest(
                tenantId, UUID.randomUUID(), "first@test.local", "F", "A", "ADMIN", false));
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", token("TENANT_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("first@test.local"));
    }
}

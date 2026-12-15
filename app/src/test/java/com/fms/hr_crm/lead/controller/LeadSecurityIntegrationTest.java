package com.fms.hr_crm.lead.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fms.hr_crm.support.TestAccess;
import org.springframework.context.annotation.Import;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class LeadSecurityIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired TestAccess access;

    private String token(String role, UUID tenantId) {
        return access.bearer(role, tenantId);
    }

    @Test
    void noTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/leads")).andExpect(status().isUnauthorized());
    }

    @Test
    void leadsAreScopedToTheTokenTenant() throws Exception {
        var tenantA = access.newTenant();
        mockMvc.perform(post("/api/leads").header("Authorization", token("TENANT_AGENT", tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Candidate\",\"phone\":\"+911234\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/leads").header("Authorization", token("TENANT_VIEWER", tenantA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/leads").header("Authorization", token("TENANT_VIEWER", access.newTenant())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void viewerCannotCreateLeads() throws Exception {
        mockMvc.perform(post("/api/leads").header("Authorization", token("TENANT_VIEWER", access.newTenant()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Candidate\",\"phone\":\"+915555\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyAdminsOnboardRecruiters() throws Exception {
        mockMvc.perform(post("/api/recruiters").header("Authorization", token("TENANT_AGENT", access.newTenant()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"R\",\"email\":\"r@test.local\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void dashboardUsesTheTokenTenant() throws Exception {
        mockMvc.perform(get("/api/dashboard/stats").header("Authorization", token("TENANT_ADMIN", access.newTenant())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLeads").value(0));
    }
}

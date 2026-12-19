package com.fms.hr_crm;

import com.fms.hr_crm.support.InvitationInbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end check of the calls between modules that used to be HTTP calls between services:
 * platform → auth (tenant admin login), platform → tenant (admin profile), tenant → auth (new agent
 * login), tenant → platform (licence check) and auth → platform (suspended tenants cannot sign in).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(InvitationInbox.class)
class ModuleWiringIntegrationTest {

    @Autowired InvitationInbox inbox;

    // Test-only seed credentials from DataInitializer (h2 profile)
    private static final String OWNER_EMAIL = "owner@hrcrm.local";
    private static final String OWNER_PASSWORD = "Owner123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @Test
    void tenantLifecycleWorksAcrossModules() throws Exception {
        var suffix = UUID.randomUUID().toString().substring(0, 8);
        var adminEmail = "admin-" + suffix + "@wiring.local";
        var agentEmail = "agent-" + suffix + "@wiring.local";
        var owner = login(OWNER_EMAIL, OWNER_PASSWORD).andExpect(status().isOk());
        var ownerToken = token(owner);

        // platform creates the tenant; auth creates the admin login; tenant creates the admin profile
        var created = mockMvc.perform(post("/api/platform/tenants").header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Wiring " + suffix, "plan", "STARTER", "adminEmail", adminEmail,
                                "adminFirstName", "Ada", "adminLastName", "Admin"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        var tenantId = objectMapper.readTree(created).get("id").asText();

        inbox.accept(adminEmail, "Admin123!");
        var adminToken = token(login(adminEmail, "Admin123!").andExpect(status().isOk()));
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email == '" + adminEmail + "')]").exists());

        // tenant checks the licence with platform, then auth creates the agent's login
        mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Ravi", "lastName", "Agent", "email", agentEmail,
                                "role", "AGENT"))))
                .andExpect(status().isCreated());
        login(agentEmail, "Agent123!").andExpect(status().is4xxClientError());   // not accepted yet
        inbox.accept(agentEmail, "Agent123!");
        login(agentEmail, "Agent123!").andExpect(status().isOk());

        // auth asks platform for the tenant's status at sign-in
        mockMvc.perform(put("/api/platform/tenants/" + tenantId + "/suspend").header("Authorization", ownerToken))
                .andExpect(status().isOk());
        login(adminEmail, "Admin123!").andExpect(status().is4xxClientError());
    }

    @Test
    void urlsNoModuleOwnsAreClosed() throws Exception {
        mockMvc.perform(get("/internal/tenants/" + UUID.randomUUID() + "/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", email, "password", password))));
    }

    private String token(ResultActions login) throws Exception {
        var body = login.andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
    }

    private String json(Map<String, ?> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}

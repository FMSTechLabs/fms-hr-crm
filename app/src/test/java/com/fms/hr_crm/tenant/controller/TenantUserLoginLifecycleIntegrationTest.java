package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.support.InvitationInbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A tenant user's login follows what the tenant admin does to them (defect D1: deleting a user used to
 * remove the profile but leave the login working).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(InvitationInbox.class)
class TenantUserLoginLifecycleIntegrationTest {

    @Autowired InvitationInbox inbox;

    // Test-only seed credentials from DataInitializer (h2 profile)
    private static final String OWNER_EMAIL = "owner@hrcrm.local";
    private static final String OWNER_PASSWORD = "Owner123!";
    private static final String TEST_PASSWORD = "Agent123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    private String adminToken;
    private String agentEmail;
    private String agentId;

    @BeforeEach
    void createTenantWithAnAgent() throws Exception {
        var suffix = UUID.randomUUID().toString().substring(0, 8);
        var adminEmail = "admin-" + suffix + "@lifecycle.local";
        agentEmail = "agent-" + suffix + "@lifecycle.local";
        var ownerToken = token(login(OWNER_EMAIL, OWNER_PASSWORD).andExpect(status().isOk()));
        mockMvc.perform(post("/api/platform/tenants").header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Lifecycle " + suffix, "plan", "PROFESSIONAL", "adminEmail", adminEmail,
                                "adminFirstName", "Ada", "adminLastName", "Admin"))))
                .andExpect(status().isCreated());
        inbox.accept(adminEmail, TEST_PASSWORD);
        adminToken = token(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk()));
        var created = mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Ravi", "lastName", "Agent", "email", agentEmail,
                                "role", "AGENT"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        agentId = objectMapper.readTree(created).get("id").asText();
        inbox.accept(agentEmail, TEST_PASSWORD);
    }

    @Test
    void deletedUserCanNeitherLogInNorRefresh() throws Exception {
        var refreshToken = field(login(agentEmail, TEST_PASSWORD).andExpect(status().isOk()), "refreshToken");

        mockMvc.perform(delete("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken))
                .andExpect(status().is2xxSuccessful());

        login(agentEmail, TEST_PASSWORD).andExpect(status().is4xxClientError());
        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshToken))))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void suspendedUserIsBlockedAndReactivatedUserGetsBackIn() throws Exception {
        mockMvc.perform(put("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("status", "SUSPENDED"))))
                .andExpect(status().isOk());
        login(agentEmail, TEST_PASSWORD).andExpect(status().is4xxClientError());

        mockMvc.perform(put("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("status", "ACTIVE"))))
                .andExpect(status().isOk());
        login(agentEmail, TEST_PASSWORD).andExpect(status().isOk());
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", email, "password", password))));
    }

    private String token(ResultActions login) throws Exception {
        return "Bearer " + field(login, "accessToken");
    }

    private String field(ResultActions result, String name) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get(name).asText();
    }

    private String json(Map<String, ?> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}

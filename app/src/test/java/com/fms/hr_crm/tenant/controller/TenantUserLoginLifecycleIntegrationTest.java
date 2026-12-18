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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
    private String adminId;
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
        var users = objectMapper.readTree(mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        adminId = users.get(0).get("id").asText();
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

    @Test
    void deletedUserIsHiddenAndTheAddressCanBeInvitedAgain() throws Exception {
        var agentSession = token(login(agentEmail, TEST_PASSWORD).andExpect(status().isOk()));
        mockMvc.perform(delete("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken))
                .andExpect(status().is2xxSuccessful());

        // access is cut on the next request, the profile is gone from lists and lookups
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", agentSession))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", adminToken))
                .andExpect(jsonPath("$[?(@.id == '" + agentId + "')]").isEmpty());

        // the same person can be invited again, with a fresh login
        mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Ravi", "lastName", "Again", "email", agentEmail, "role", "AGENT"))))
                .andExpect(status().isCreated());
        inbox.accept(agentEmail, "Again1234x");
        login(agentEmail, "Again1234x").andExpect(status().isOk());
        login(agentEmail, TEST_PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void deactivatedUserIsBlockedUntilReactivated() throws Exception {
        mockMvc.perform(put("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("status", "DEACTIVATED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEACTIVATED"));
        login(agentEmail, TEST_PASSWORD).andExpect(status().is4xxClientError());
        mockMvc.perform(put("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("status", "DELETED"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theFirstAdminIsTheOwnerAndTheOnlyOwnerCannotBeRemoved() throws Exception {
        mockMvc.perform(get("/api/tenant/admin/users/" + adminId).header("Authorization", adminToken))
                .andExpect(jsonPath("$.role").value("OWNER"));
        mockMvc.perform(delete("/api/tenant/admin/users/" + adminId).header("Authorization", adminToken))
                .andExpect(status().isConflict());
        mockMvc.perform(put("/api/tenant/admin/users/" + adminId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("role", "ADMIN"))))
                .andExpect(status().isConflict());
        mockMvc.perform(put("/api/tenant/admin/users/" + adminId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("status", "SUSPENDED"))))
                .andExpect(status().isConflict());

        // once someone else is an owner, that owner may make the first one an admin (nobody changes their own role)
        mockMvc.perform(put("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("role", "OWNER"))))
                .andExpect(status().isOk());
        var secondOwner = token(login(agentEmail, TEST_PASSWORD).andExpect(status().isOk()));
        mockMvc.perform(put("/api/tenant/admin/users/" + adminId).header("Authorization", secondOwner)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("role", "ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void aRoleChangeReachesTheLoginAndSignsTheUserOut() throws Exception {
        var agentSession = token(login(agentEmail, TEST_PASSWORD).andExpect(status().isOk()));
        mockMvc.perform(put("/api/tenant/admin/users/" + agentId).header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("role", "VIEWER"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/viewer/leads").header("Authorization", agentSession))
                .andExpect(status().isUnauthorized());
        var viewer = objectMapper.readTree(login(agentEmail, TEST_PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        org.assertj.core.api.Assertions.assertThat(viewer.get("user").get("role").asText()).isEqualTo("TENANT_VIEWER");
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

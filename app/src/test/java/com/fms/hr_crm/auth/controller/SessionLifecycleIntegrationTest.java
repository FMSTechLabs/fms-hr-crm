package com.fms.hr_crm.auth.controller;

import com.fms.hr_crm.support.InvitationInbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.PostgresTestContainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Identity, memberships and sessions (SaaS Phase 1.3, 1.4a) on PostgreSQL: each login is a session carried in the
 * token, logout ends only that session, a password change ends all of them, tenant users get a membership, and every
 * request re-checks the session, so logout and tenant suspension lock users out at once.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("pgtest")
@Import({PostgresTestContainer.class, InvitationInbox.class})
class SessionLifecycleIntegrationTest {

    @Autowired InvitationInbox inbox;

    // Test-only seed credentials from DataInitializer
    private static final String OWNER_EMAIL = "owner@hrcrm.local";
    private static final String OWNER_PASSWORD = "Owner123!";
    private static final String TEST_PASSWORD = "Admin123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;

    private String adminEmail;
    private String ownerToken;
    private String tenantId;

    @BeforeEach
    void createTenant() throws Exception {
        var suffix = UUID.randomUUID().toString().substring(0, 8);
        adminEmail = "admin-" + suffix + "@sessions.local";
        ownerToken = "Bearer " + json(login(OWNER_EMAIL, OWNER_PASSWORD).andExpect(status().isOk())).get("accessToken").asText();
        var created = mockMvc.perform(post("/api/platform/tenants").header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Sessions " + suffix, "plan", "STARTER",
                                "adminEmail", adminEmail, "adminFirstName", "Ada", "adminLastName", "Admin"))))
                .andExpect(status().isCreated());
        inbox.accept(adminEmail, TEST_PASSWORD);
        tenantId = json(created).get("id").asText();
        mockMvc.perform(put("/api/platform/tenants/" + tenantId + "/activate").header("Authorization", ownerToken))
                .andExpect(status().isOk());
    }

    @Test
    void logoutLocksTheAccessTokenOutAtOnce() throws Exception {
        var login = json(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk()));
        var bearer = "Bearer " + login.get("accessToken").asText();
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", bearer)).andExpect(status().isOk());

        mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("refreshToken", login.get("refreshToken").asText()))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", bearer)).andExpect(status().isUnauthorized());
    }

    @Test
    void suspendingTheTenantLocksSignedInUsersOutAtOnce() throws Exception {
        var bearer = "Bearer " + json(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk())).get("accessToken").asText();
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", bearer)).andExpect(status().isOk());

        mockMvc.perform(put("/api/platform/tenants/" + tenantId + "/suspend").header("Authorization", ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", bearer)).andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/platform/tenants/" + tenantId + "/activate").header("Authorization", ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", bearer)).andExpect(status().isOk());
    }

    @Test
    void loginOpensASessionAndTheTokenCarriesSessionAndMembership() throws Exception {
        var body = json(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk()));
        var claims = claims(body.get("accessToken").asText());

        var sid = UUID.fromString(claims.get("sid").asText());
        var mid = UUID.fromString(claims.get("mid").asText());
        assertThat(jdbc.queryForObject("select count(*) from auth.user_sessions where id = ? and revoked_at is null",
                Integer.class, sid)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from auth.tenant_memberships where id = ?", String.class, mid))
                .isEqualTo("ACTIVE");
    }

    @Test
    void emailIsMatchedWithoutCaseOrSpaces() throws Exception {
        login("  " + adminEmail.toUpperCase() + " ", TEST_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void logoutEndsOnlyThatDevicesSession() throws Exception {
        var laptop = json(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk())).get("refreshToken").asText();
        var phone = json(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk())).get("refreshToken").asText();

        mockMvc.perform(post("/auth/logout").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("refreshToken", laptop)))).andExpect(status().isOk());

        refresh(laptop).andExpect(status().is4xxClientError());
        refresh(phone).andExpect(status().isOk());
    }

    @Test
    void refreshKeepsTheSameSession() throws Exception {
        var first = json(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk()));
        var refreshed = json(refresh(first.get("refreshToken").asText()).andExpect(status().isOk()));
        assertThat(claims(refreshed.get("accessToken").asText()).get("sid"))
                .isEqualTo(claims(first.get("accessToken").asText()).get("sid"));
    }

    @Test
    void changingThePasswordEndsEverySession() throws Exception {
        var laptop = json(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk()));
        var phone = json(login(adminEmail, TEST_PASSWORD).andExpect(status().isOk())).get("refreshToken").asText();

        mockMvc.perform(post("/auth/change-password")
                        .header("Authorization", "Bearer " + laptop.get("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("currentPassword", TEST_PASSWORD,
                                "newPassword", "Changed123!"))))
                .andExpect(status().isOk());

        refresh(laptop.get("refreshToken").asText()).andExpect(status().is4xxClientError());
        refresh(phone).andExpect(status().is4xxClientError());
        var userId = UUID.fromString(claims(laptop.get("accessToken").asText()).get("userId").asText());
        assertThat(jdbc.queryForObject("select count(*) from auth.user_sessions where user_id = ? and revoke_reason = 'PASSWORD_CHANGED'",
                Integer.class, userId)).isEqualTo(2);
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", email, "password", password))));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    /** Reads the (already verified by the server) token payload. */
    private JsonNode claims(String jwt) throws Exception {
        return objectMapper.readTree(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]));
    }
}

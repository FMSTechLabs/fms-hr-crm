package com.fms.hr_crm.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Uses the seeded users from DataInitializer on the H2 "local" profile. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class AuthSecurityIntegrationTest {

    // Test-only seed credentials from DataInitializer
    private static final String OWNER_EMAIL = "owner@hrcrm.local";
    private static final String OWNER_PASSWORD = "Owner123!";
    private static final String AGENT_EMAIL = "recruiter@demo.local";
    private static final String AGENT_PASSWORD = "Admin123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    private String login(String email, String password) throws Exception {
        var body = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }

    private String registerBody(String email) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "email", email, "password", "Password1!", "firstName", "T", "lastName", "U",
                "role", "PLATFORM_VIEWER", "userType", "PLATFORM"));
    }

    @Test
    void registerWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(registerBody("anon@x.local")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registerAsAgentIsForbidden() throws Exception {
        mockMvc.perform(post("/auth/register").header("Authorization", "Bearer " + login(AGENT_EMAIL, AGENT_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON).content(registerBody("agent-made@x.local")))
                .andExpect(status().isForbidden());
    }

    @Test
    void registerAsPlatformAdminReturnsTheNewUserId() throws Exception {
        mockMvc.perform(post("/auth/register").header("Authorization", "Bearer " + login(OWNER_EMAIL, OWNER_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON).content(registerBody("viewer@x.local")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").exists());
    }

    @Test
    void supportResetIsNotExposedOverHttp() throws Exception {
        // password resets go through the platform module's support API, which calls auth in process
        mockMvc.perform(post("/auth/admin/reset-password").header("Authorization", "Bearer " + login(AGENT_EMAIL, AGENT_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", OWNER_EMAIL, "newPassword", "Hacked123!"))))
                .andExpect(status().isNotFound());
    }
}

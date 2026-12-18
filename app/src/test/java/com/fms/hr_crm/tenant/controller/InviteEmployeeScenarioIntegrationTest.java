package com.fms.hr_crm.tenant.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.InvitationInbox;
import com.fms.hr_crm.support.TestAccess;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 2 "done when": scenario B of the requirements (an owner invites a sales agent, who activates the account,
 * signs in and sees only their own records), and deactivation cuts access on the very next request.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class InviteEmployeeScenarioIntegrationTest {

    private static final String PASSWORD = "Mango1234x";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;

    @Test
    void anOwnerInvitesASalesAgentWhoSeesOnlyTheirOwnRecordsUntilDeactivated() throws Exception {
        var tenant = access.newTenant();
        var owner = access.bearer("TENANT_OWNER", tenant);
        var colleague = access.bearer("SALES_AGENT", tenant);
        var email = "employee-" + UUID.randomUUID().toString().substring(0, 8) + "@scenario.local";

        // 1–7: the owner invites a sales agent into a team; the licence is checked; the email goes out
        var team = json(mockMvc.perform(post("/api/tenant/admin/teams").header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("name", "Sales")))))
                .get("id").asText();
        var profile = json(mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Esha", "lastName", "E", "email", email, "role", "AGENT",
                                "teamId", team))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INVITED")));
        var token = inbox.token(email);

        // 8–11: the link opens the invitation; choosing a password activates the account (the email is verified)
        mockMvc.perform(post("/auth/invitations/preview").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("token", token))))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("SALES_AGENT"));
        mockMvc.perform(post("/auth/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("token", token, "password", PASSWORD, "acceptTerms", true))))
                .andExpect(status().is2xxSuccessful());

        // 12: they sign in
        var signedIn = json(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("username", email, "password", PASSWORD))))
                .andExpect(status().isOk()));
        assertThat(signedIn.get("user").get("emailVerified").asBoolean()).isTrue();
        var employee = "Bearer " + signedIn.get("accessToken").asText();
        mockMvc.perform(get("/api/tenant/admin/users/" + profile.get("id").asText()).header("Authorization", owner))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // 13: only permitted records: their own leads, never a colleague's, and no admin screens
        var mine = lead(employee);
        var theirs = lead(colleague);
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", employee))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(mine));
        mockMvc.perform(get("/api/tenant/agent/leads/" + theirs).header("Authorization", employee))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", employee))
                .andExpect(status().isForbidden());

        // deactivation cuts access on the next request, with the token they already hold
        mockMvc.perform(put("/api/tenant/admin/users/" + profile.get("id").asText()).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("status", "DEACTIVATED"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", employee))
                .andExpect(status().isUnauthorized());
    }

    private String lead(String bearer) throws Exception {
        return json(mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("firstName", "L", "phone", "1"))))
                .andExpect(status().isCreated())).get("id").asText();
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String body(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}

package com.fms.hr_crm.auth.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.InvitationInbox;
import com.fms.hr_crm.support.TestAccess;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Step 2.6: one account in several organisations, a picker after sign-in and switching between them. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class MultiTenantMembershipIntegrationTest {

    private static final String PASSWORD = "Mango1234x";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;

    private UUID tenantA;
    private UUID tenantB;
    private String adminA;
    private String adminB;
    private String email;
    private String profileInB;

    @BeforeEach
    void ravi_works_for_two_agencies() throws Exception {
        tenantA = access.newTenant();
        tenantB = access.newTenant();
        adminA = access.bearer("TENANT_OWNER", tenantA);
        adminB = access.bearer("TENANT_OWNER", tenantB);
        email = "ravi-" + UUID.randomUUID().toString().substring(0, 8) + "@two.local";

        invite(adminA, "AGENT").andExpect(status().isCreated());
        inbox.accept(email, PASSWORD);

        // the second agency invites the same address: no new account, a membership waiting for him
        profileInB = json(invite(adminB, "VIEWER").andExpect(status().isCreated())).get("id").asText();
        var token = inbox.token(email);
        mockMvc.perform(post("/auth/invitations/preview").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("token", token))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existingAccount").value(true))
                .andExpect(jsonPath("$.role").value("TENANT_VIEWER"));
        mockMvc.perform(post("/auth/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("token", token, "acceptTerms", true))))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void signInListsBothOrganisationsAndSwitchingOpensANewSession() throws Exception {
        var first = json(login().andExpect(status().isOk()));
        assertThat(first.get("memberships")).hasSize(2);
        assertThat(first.get("user").get("tenantId").asText()).isEqualTo(tenantA.toString());
        var bearerA = "Bearer " + first.get("accessToken").asText();
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", bearerA)).andExpect(status().isOk());

        var switched = json(mockMvc.perform(post("/auth/switch-tenant").header("Authorization", bearerA)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("tenantId", tenantB))))
                .andExpect(status().isOk()));
        assertThat(switched.get("user").get("role").asText()).isEqualTo("TENANT_VIEWER");
        assertThat(switched.get("user").get("tenantId").asText()).isEqualTo(tenantB.toString());
        var bearerB = "Bearer " + switched.get("accessToken").asText();

        // the old session ended; the new one is a viewer in B, who can read but not write
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", bearerA)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tenant/viewer/leads").header("Authorization", bearerB)).andExpect(status().isOk());
        mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", bearerB)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("firstName", "X", "phone", "1"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/auth/memberships").header("Authorization", bearerB))
                .andExpect(jsonPath("$[?(@.current == true)].tenantId").value(tenantB.toString()));

        // a refreshed token stays in B, and the next sign-in starts where he left off
        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("refreshToken", switched.get("refreshToken").asText()))))
                .andExpect(jsonPath("$.user.tenantId").value(tenantB.toString()));
        assertThat(json(login()).get("user").get("tenantId").asText()).isEqualTo(tenantB.toString());

        // not a member: no way in
        mockMvc.perform(post("/auth/switch-tenant").header("Authorization", bearerB)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("tenantId", access.newTenant()))))
                .andExpect(status().isNotFound());
    }

    @Test
    void anOrganisationCanOnlyRemoveItsOwnMembership() throws Exception {
        mockMvc.perform(delete("/api/tenant/admin/users/" + profileInB).header("Authorization", adminB))
                .andExpect(status().is2xxSuccessful());

        // the account and the other agency are untouched
        var signedIn = json(login().andExpect(status().isOk()));
        assertThat(signedIn.get("memberships")).hasSize(1);
        assertThat(signedIn.get("user").get("tenantId").asText()).isEqualTo(tenantA.toString());
    }

    @Test
    void blockedInOneOrganisationSignsInToTheOther() throws Exception {
        var profileInA = json(mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", adminA))
                .andExpect(status().isOk()));
        String idInA = null;
        for (var user : profileInA) {
            if (email.equals(user.get("email").asText())) idInA = user.get("id").asText();
        }
        mockMvc.perform(put("/api/tenant/admin/users/" + idInA).header("Authorization", adminA)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("status", "SUSPENDED"))))
                .andExpect(status().isOk());

        var signedIn = json(login().andExpect(status().isOk()));
        assertThat(signedIn.get("user").get("tenantId").asText()).isEqualTo(tenantB.toString());
        assertThat(signedIn.get("memberships")).hasSize(1);
    }

    private ResultActions invite(String bearer, String role) throws Exception {
        return mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("firstName", "Ravi", "lastName", "K", "email", email, "role", role))));
    }

    private ResultActions login() throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("username", email, "password", PASSWORD))));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String body(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}

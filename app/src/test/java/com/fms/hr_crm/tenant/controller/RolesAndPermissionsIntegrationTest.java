package com.fms.hr_crm.tenant.controller;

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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Step 2.5: permissions per endpoint, custom roles that narrow a built-in role, and whose leads each user sees. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class RolesAndPermissionsIntegrationTest {

    private static final String PASSWORD = "Mango1234x";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;

    private String admin;
    private String suffix;

    @BeforeEach
    void aTenant() {
        admin = access.bearer("TENANT_ADMIN", access.newTenant());
        suffix = UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void agentsSeeOnlyTheirOwnLeadsAndAdminsSeeAll() throws Exception {
        var ravi = person("ravi", "AGENT");
        var meera = person("meera", "AGENT");
        var lead = objectMapper.readTree(mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", ravi.bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("firstName", "Asha", "phone", "999"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/tenant/agent/leads/" + lead).header("Authorization", ravi.bearer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/agent/leads/" + lead).header("Authorization", meera.bearer)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tenant/viewer/leads").header("Authorization", meera.bearer))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(put("/api/tenant/agent/leads/" + lead).header("Authorization", meera.bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("notes", "mine now"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tenant/admin/leads").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id == '" + lead + "')]").exists());
    }

    @Test
    void aCustomRoleNarrowsWhatItsUsersMayDo() throws Exception {
        var ravi = person("ravi", "AGENT");
        mockMvc.perform(get("/api/tenant/me/access").header("Authorization", ravi.bearer))
                .andExpect(jsonPath("$.dataScope").value("OWN"))
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("LEADS_CREATE")));

        // more than the base role allows is refused
        roles(Map.of("name", "Super agent", "baseRole", "AGENT", "permissions", List.of("USERS_DELETE")))
                .andExpect(status().isBadRequest());
        var readOnly = objectMapper.readTree(roles(Map.of("name", "Read-only agent", "baseRole", "AGENT",
                        "permissions", List.of("LEADS_VIEW", "CLIENTS_VIEW")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/tenant/admin/users/" + ravi.profileId + "/custom-role").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("customRoleId", readOnly))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.customRoleId").value(readOnly));

        mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", ravi.bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("firstName", "Asha", "phone", "999"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", ravi.bearer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/me/access").header("Authorization", ravi.bearer))
                .andExpect(jsonPath("$.customRoleId").value(readOnly))
                .andExpect(jsonPath("$.permissions.length()").value(2));

        // a role in use can't be deleted; agents can't manage roles
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                        "/api/tenant/admin/roles/" + readOnly).header("Authorization", admin))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/tenant/admin/roles").header("Authorization", ravi.bearer)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tenant/admin/permissions").header("Authorization", admin))
                .andExpect(jsonPath("$.roles.length()").value(6));
    }

    @Test
    void managersSeeTheirTeamsLeads() throws Exception {
        var team = objectMapper.readTree(mockMvc.perform(post("/api/tenant/admin/teams").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", "North " + suffix))))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString()).get("id").asText();
        var manager = person("manager", "MANAGER", team);
        var teamAgent = person("north", "AGENT", team);
        var otherAgent = person("south", "AGENT", null);

        var northLead = createLead(teamAgent.bearer);
        var southLead = createLead(otherAgent.bearer);

        mockMvc.perform(get("/api/tenant/agent/leads/" + northLead).header("Authorization", manager.bearer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/agent/leads/" + southLead).header("Authorization", manager.bearer)).andExpect(status().isNotFound());
    }

    // ── helpers ──

    private record Person(String bearer, String profileId) {}

    private Person person(String name, String role) throws Exception {
        return person(name, role, null);
    }

    private Person person(String name, String role, String teamId) throws Exception {
        var email = name + "-" + suffix + "@roles.local";
        var body = new java.util.HashMap<String, Object>(Map.of("firstName", name, "lastName", "T", "email", email, "role", role));
        if (teamId != null) body.put("teamId", teamId);
        var profile = objectMapper.readTree(mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
        inbox.accept(email, PASSWORD);
        var login = objectMapper.readTree(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        return new Person("Bearer " + login.get("accessToken").asText(), profile);
    }

    private String createLead(String bearer) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("firstName", "L", "phone", "1"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private ResultActions roles(Map<String, ?> body) throws Exception {
        return mockMvc.perform(post("/api/tenant/admin/roles").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}

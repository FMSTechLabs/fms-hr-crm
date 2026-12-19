package com.fms.hr_crm.notification;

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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Assigning a lead puts a notification in the new agent's inbox only; people read it and choose how to be told. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class InAppNotificationIntegrationTest {

    private static final String PASSWORD = "Str0ng!pass";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;

    private String admin;
    private final String suffix = UUID.randomUUID().toString().substring(0, 8);

    @Test
    void anAssignedLeadReachesOnlyTheNewAgent() throws Exception {
        admin = access.bearer("TENANT_ADMIN", access.newTenant());
        var ravi = person("ravi");
        var meera = person("meera");
        var lead = json(mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", ravi.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("firstName", "Asha", "lastName", "K", "phone", "1")))))
                .get("id").asText();

        mockMvc.perform(patch("/api/tenant/admin/leads/" + lead + "/assign").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("agentId", meera.profileId()))))
                .andExpect(status().isOk());

        var page = json(mockMvc.perform(get("/api/notifications").header("Authorization", meera.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.content[0].title").value("New lead: Asha K"))
                .andExpect(jsonPath("$.content[0].link").value("/tenant/leads")));
        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", ravi.bearer()))
                .andExpect(jsonPath("$.unread").value(0));

        var id = page.get("content").get(0).get("id").asText();
        mockMvc.perform(post("/api/notifications/" + id + "/read").header("Authorization", ravi.bearer()))
                .andExpect(status().isNotFound()); // not Ravi's
        mockMvc.perform(post("/api/notifications/" + id + "/read").header("Authorization", meera.bearer()))
                .andExpect(jsonPath("$.read").value(true));
        mockMvc.perform(post("/api/notifications/read-all").header("Authorization", meera.bearer()))
                .andExpect(jsonPath("$.marked").value(0));

        mockMvc.perform(put("/api/notifications/preferences").header("Authorization", meera.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("choices", List.of(Map.of("category", "LEAD_ASSIGNED", "inApp", false, "email", true))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.category=='LEAD_ASSIGNED')].inApp").value(false));
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications").header("Authorization", access.platformUser("PLATFORM_ADMIN").bearer()))
                .andExpect(jsonPath("$.unread").value(0));
    }

    private record Person(String bearer, String profileId) {}

    private Person person(String name) throws Exception {
        var email = name + "-" + suffix + "@notify.local";
        var profile = json(mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", name, "lastName", "T", "email", email, "role", "AGENT"))))
                .andExpect(status().isCreated())).get("id").asText();
        inbox.accept(email, PASSWORD);
        var login = json(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("username", email, "password", PASSWORD)))).andExpect(status().isOk()));
        return new Person("Bearer " + login.get("accessToken").asText(), profile);
    }

    private String body(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}

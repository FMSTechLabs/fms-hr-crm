package com.fms.hr_crm.tenant.timeline;

import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Notes and the activity timeline of clients, properties and leads, and who may see or change them. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class ActivityTimelineIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;

    private UUID tenant;
    private String agent;

    @BeforeEach
    void aTenant() {
        tenant = access.newTenant();
        agent = access.bearer("SALES_AGENT", tenant);
    }

    @Test
    void aClientsTimelineShowsItsNotesAppointmentsAndDeals() throws Exception {
        var client = create("/api/tenant/agent/clients", Map.of("firstName", "Asha"));
        var property = create("/api/tenant/agent/properties", Map.of("title", "Flat 4B", "category", "RESIDENTIAL"));
        create("/api/tenant/agent/appointments", Map.of("clientId", client, "propertyId", property,
                "scheduledAt", "2030-01-10T11:00:00", "notes", "site visit"));
        create("/api/tenant/agent/deals", Map.of("clientId", client, "propertyId", property));
        create("/api/tenant/agent/notes", Map.of("entityType", "CLIENT", "entityId", client, "content", "wants 2BHK"));

        mockMvc.perform(get("/api/tenant/agent/timeline").param("entityType", "CLIENT").param("entityId", client)
                        .header("Authorization", agent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].kind").value("APPOINTMENT"))
                .andExpect(jsonPath("$[?(@.kind=='NOTE')].detail").value("wants 2BHK"))
                .andExpect(jsonPath("$[?(@.kind=='DEAL')].title").value("Deal open"))
                .andExpect(jsonPath("$[?(@.kind=='CREATED')].title").value("Client added"));
        mockMvc.perform(get("/api/tenant/agent/timeline").param("entityType", "PROPERTY").param("entityId", property)
                        .header("Authorization", agent))
                .andExpect(jsonPath("$.length()").value(3));
        mockMvc.perform(get("/api/tenant/agent/notes").param("entityType", "CLIENT").param("entityId", client)
                        .header("Authorization", agent))
                .andExpect(jsonPath("$[0].content").value("wants 2BHK"));
    }

    @Test
    void othersCannotReadOrAnnotateRecordsOutsideTheirScope() throws Exception {
        var client = create("/api/tenant/agent/clients", Map.of("firstName", "Asha"));
        var note = create("/api/tenant/agent/notes", Map.of("entityType", "CLIENT", "entityId", client, "content", "private"));
        var otherAgent = access.bearer("SALES_AGENT", tenant);
        var viewer = access.bearer("TENANT_VIEWER", tenant);
        var admin = access.bearer("TENANT_ADMIN", tenant);
        var elsewhere = access.bearer("TENANT_ADMIN", access.newTenant());

        mockMvc.perform(get("/api/tenant/agent/timeline").param("entityType", "CLIENT").param("entityId", client)
                .header("Authorization", otherAgent)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tenant/agent/clients/" + client).header("Authorization", otherAgent))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tenant/agent/notes").param("entityType", "CLIENT").param("entityId", client)
                .header("Authorization", elsewhere)).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/tenant/agent/notes").header("Authorization", otherAgent)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityType", "CLIENT", "entityId", client, "content", "x"))))
                .andExpect(status().isNotFound());

        // a viewer reads everything but cannot add or remove notes
        mockMvc.perform(get("/api/tenant/viewer/notes").param("entityType", "CLIENT").param("entityId", client)
                .header("Authorization", viewer)).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/tenant/viewer/timeline").param("entityType", "CLIENT").param("entityId", client)
                .header("Authorization", viewer)).andExpect(status().isOk());
        mockMvc.perform(post("/api/tenant/agent/notes").header("Authorization", viewer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityType", "CLIENT", "entityId", client, "content", "x"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/tenant/agent/notes/" + note).header("Authorization", viewer))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/tenant/agent/timeline").param("entityType", "DEAL").param("entityId", client)
                .header("Authorization", admin)).andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/tenant/agent/notes/" + note).header("Authorization", admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/tenant/agent/timeline").param("entityType", "CLIENT").param("entityId", client))
                .andExpect(status().isUnauthorized());
    }

    private String create(String url, Map<String, Object> body) throws Exception {
        var response = mockMvc.perform(post(url).header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asText();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}

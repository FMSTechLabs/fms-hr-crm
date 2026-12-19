package com.fms.hr_crm.tenant.leads;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lead import, export, bulk assignment and duplicate merging, end to end with the permission checks. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class LeadToolsIntegrationTest {

    private static final String PASSWORD = "Mango1234x";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;

    private UUID tenant;
    private String admin;
    private final String suffix = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void aTenant() {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
    }

    @Test
    void importPreviewThenImportSkippingDuplicatesAndExport() throws Exception {
        var file = file("First name,Last name,Email,Phone,Status\n"
                + "Asha,K,asha@x.com,+91 98765 43210,QUALIFIED\n"
                + "Asha again,,ASHA@x.com,,\n"
                + ",,nobody@x.com,,\n"
                + "\"Doe, Jane\",,,020 1234 5678,\n");

        mockMvc.perform(multipart("/api/tenant/admin/leads/import").file(file).param("preview", "true")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preview").value(true))
                .andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.duplicates").value(1))
                .andExpect(jsonPath("$.failed").value(1));
        mockMvc.perform(get("/api/tenant/admin/leads").header("Authorization", admin))
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(multipart("/api/tenant/admin/leads/import").file(file).header("Authorization", admin))
                .andExpect(jsonPath("$.created").value(2));
        mockMvc.perform(multipart("/api/tenant/admin/leads/import").file(file).header("Authorization", admin))
                .andExpect(jsonPath("$.created").value(0))
                .andExpect(jsonPath("$.duplicates").value(3));

        var csv = mockMvc.perform(get("/api/tenant/admin/leads/export").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("leads-")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).contains("First name,Last name").contains("\"Doe, Jane\"").contains("QUALIFIED");

        mockMvc.perform(multipart("/api/tenant/admin/leads/import").file(file("x,y\n1,2\n")).header("Authorization", admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A 'First name' column is needed"));
    }

    @Test
    void permissionsDecideWhoMayImportExportAssignAndMerge() throws Exception {
        var viewer = access.bearer("TENANT_VIEWER", tenant);
        var agent = access.bearer("SALES_AGENT", tenant);
        mockMvc.perform(multipart("/api/tenant/admin/leads/import").file(file("Name\nA\n")).header("Authorization", viewer))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tenant/admin/leads/export").header("Authorization", agent)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tenant/admin/leads/duplicates").header("Authorization", viewer)).andExpect(status().isOk());
        mockMvc.perform(post("/api/tenant/admin/leads/bulk-assign").header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("leadIds", List.of(UUID.randomUUID()), "agentId", UUID.randomUUID()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/tenant/admin/leads/" + UUID.randomUUID() + "/merge").header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("otherId", UUID.randomUUID()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tenant/admin/leads/duplicates")).andExpect(status().isUnauthorized());
    }

    @Test
    void bulkAssignToARealColleagueTellsThemOnce() throws Exception {
        var meera = person("meera");
        var a = createLead("A", "a@x.com");
        var b = createLead("B", "b@x.com");

        mockMvc.perform(post("/api/tenant/admin/leads/bulk-assign").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("leadIds", List.of(a, b), "agentId", meera.userId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigned").value(2));
        mockMvc.perform(get("/api/notifications").header("Authorization", meera.bearer()))
                .andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.content[0].title").value("2 leads were assigned to you"));
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", meera.bearer()))
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(post("/api/tenant/admin/leads/bulk-assign").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("leadIds", List.of(a), "agentId", UUID.randomUUID()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicatesAreFoundAndMerged() throws Exception {
        var keep = createLead("Asha", "asha@x.com");
        var other = createLead("Asha K", "ASHA@x.com");
        createLead("Ravi", "ravi@x.com");
        mockMvc.perform(post("/api/tenant/agent/notes").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("entityType", "LEAD", "entityId", other, "content", "called once"))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/tenant/admin/leads/duplicates").header("Authorization", admin))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].reason").value("Same email"))
                .andExpect(jsonPath("$[0].leads.length()").value(2));

        mockMvc.perform(post("/api/tenant/admin/leads/" + keep + "/merge").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("otherId", other))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(keep));
        mockMvc.perform(get("/api/tenant/admin/leads/duplicates").header("Authorization", admin))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/tenant/agent/notes").param("entityType", "LEAD").param("entityId", keep)
                        .header("Authorization", admin))
                .andExpect(jsonPath("$[0].content").value("called once"));
        mockMvc.perform(get("/api/tenant/agent/leads/" + other).header("Authorization", admin))
                .andExpect(status().isNotFound());
    }

    private String createLead(String name, String email) throws Exception {
        return json(mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("firstName", name, "email", email))))
                .andExpect(status().isCreated())).get("id").asText();
    }

    private record Person(String bearer, String userId) {}

    private Person person(String name) throws Exception {
        var email = name + "-" + suffix + "@leadtools.local";
        mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", name, "lastName", "T", "email", email, "role", "AGENT"))))
                .andExpect(status().isCreated());
        inbox.accept(email, PASSWORD);
        var login = json(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("username", email, "password", PASSWORD)))).andExpect(status().isOk()));
        return new Person("Bearer " + login.get("accessToken").asText(), login.get("user").get("id").asText());
    }

    private static MockMultipartFile file(String text) {
        return new MockMultipartFile("file", "leads.csv", "text/csv", text.getBytes(StandardCharsets.UTF_8));
    }

    private String body(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}

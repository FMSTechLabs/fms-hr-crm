package com.fms.hr_crm.tenant.documents;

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
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Files on records, kept in local storage: upload, list, download, delete, and who may do which. */
@SpringBootTest(properties = "app.storage.local.root=target/test-documents")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class DocumentsIntegrationTest {

    private static final String PASSWORD = "Mango1234x";
    private static final byte[] PDF = "%PDF-1.4 sale deed".getBytes(StandardCharsets.US_ASCII);

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;

    private UUID tenant;
    private String admin;
    private String lead;
    private final String suffix = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void aLead() throws Exception {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
        lead = json(mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("firstName", "Asha"))))
                .andExpect(status().isCreated())).get("id").asText();
    }

    @Test
    void filesAreUploadedListedDownloadedAndDeleted() throws Exception {
        var id = json(upload(admin, "LEAD", lead, new MockMultipartFile("file", "Sale deed.pdf", "application/octet-stream", PDF))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.sizeBytes").value(PDF.length))).get("id").asText();

        mockMvc.perform(get("/api/tenant/documents").param("entityType", "LEAD").param("entityId", lead)
                        .header("Authorization", admin))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fileName").value("Sale deed.pdf"));
        mockMvc.perform(get("/api/tenant/documents/" + id + "/link").header("Authorization", admin))
                .andExpect(jsonPath("$.url").doesNotExist());
        mockMvc.perform(get("/api/tenant/documents/" + id + "/content").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(PDF));
        mockMvc.perform(get("/api/tenant/billing/usage").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.key=='STORAGE_MB')].used").value(1));

        mockMvc.perform(delete("/api/tenant/documents/" + id).header("Authorization", admin)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/tenant/documents/" + id + "/content").header("Authorization", admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void badFilesAndOutsidersAreRefused() throws Exception {
        upload(admin, "LEAD", lead, new MockMultipartFile("file", "invoice.pdf", "application/pdf", "MZ program".getBytes()))
                .andExpect(status().isBadRequest());
        upload(admin, "DEAL", lead, new MockMultipartFile("file", "a.pdf", "application/pdf", PDF)).andExpect(status().isBadRequest());
        upload(access.bearer("TENANT_VIEWER", tenant), "LEAD", lead, new MockMultipartFile("file", "a.pdf", "application/pdf", PDF))
                .andExpect(status().isForbidden());

        var id = json(upload(admin, "LEAD", lead, new MockMultipartFile("file", "a.pdf", "application/pdf", PDF))
                .andExpect(status().isCreated())).get("id").asText();
        var agent = person("ravi"); // sees only their own leads
        mockMvc.perform(get("/api/tenant/documents/" + id + "/content").header("Authorization", agent))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tenant/documents").param("entityType", "LEAD").param("entityId", lead)
                .header("Authorization", agent)).andExpect(status().isNotFound());

        var otherTenant = access.bearer("TENANT_ADMIN", access.newTenant());
        mockMvc.perform(get("/api/tenant/documents/" + id + "/content").header("Authorization", otherTenant))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tenant/documents/" + id + "/content")).andExpect(status().isUnauthorized());
    }

    private ResultActions upload(String bearer, String type, String entityId, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart("/api/tenant/documents").file(file).param("entityType", type)
                .param("entityId", entityId).header("Authorization", bearer));
    }

    private String person(String name) throws Exception {
        var email = name + "-" + suffix + "@docs.local";
        mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", name, "lastName", "T", "email", email, "role", "AGENT"))))
                .andExpect(status().isCreated());
        inbox.accept(email, PASSWORD);
        var login = json(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("username", email, "password", PASSWORD)))).andExpect(status().isOk()));
        return "Bearer " + login.get("accessToken").asText();
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String body(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}

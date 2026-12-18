package com.fms.hr_crm.platform.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Step 1.6: creating a tenant provisions it step by step; a failed step leaves the tenant PROVISIONING_FAILED with the
 * error recorded, and a platform admin can retry it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class TenantProvisioningIntegrationTest {

    private static final String PASSWORD = "Admin123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;

    @Test
    void aNewTenantIsProvisionedAndUsable() throws Exception {
        var admin = access.platformUser("PLATFORM_ADMIN").bearer();
        var email = "admin-" + UUID.randomUUID() + "@prov.local";

        var tenantId = createTenant(admin, email).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("TRIAL"))
                .andReturn().getResponse().getContentAsString();
        var id = objectMapper.readTree(tenantId).get("id").asText();

        mockMvc.perform(get("/api/platform/tenants/" + id + "/provisioning").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.attempts").value(1))
                .andExpect(jsonPath("$.needsAdminPassword").value(false))
                .andExpect(jsonPath("$.steps.length()").value(4))
                .andExpect(jsonPath("$.steps[?(@.completed == false)]").isEmpty());
        login(email).andExpect(status().isOk());
    }

    @Test
    void aFailedProvisioningIsRecordedAndCanBeRetried() throws Exception {
        var admin = access.platformUser("PLATFORM_ADMIN").bearer();
        var takenEmail = "admin-" + UUID.randomUUID() + "@prov.local";
        createTenant(admin, takenEmail).andExpect(status().isCreated());

        // the admin email is already in use, so creating the login fails
        var body = createTenant(admin, takenEmail).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PROVISIONING_FAILED"))
                .andReturn().getResponse().getContentAsString();
        var id = objectMapper.readTree(body).get("id").asText();
        var provisioning = "/api/platform/tenants/" + id + "/provisioning";

        mockMvc.perform(get(provisioning).header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failedStep").value("CREATE_ADMIN_LOGIN"))
                .andExpect(jsonPath("$.lastError").isNotEmpty())
                .andExpect(jsonPath("$.needsAdminPassword").value(true))
                .andExpect(jsonPath("$.steps[0].completed").value(true));

        // nobody can use the tenant, or switch it on by hand, while it is not provisioned
        mockMvc.perform(put("/api/platform/tenants/" + id + "/activate").header("Authorization", admin))
                .andExpect(status().isConflict());
        // the password is never stored, so a retry that still has to create the login needs it
        mockMvc.perform(post(provisioning + "/retry").header("Authorization", admin))
                .andExpect(status().isBadRequest());

        var newEmail = "admin-" + UUID.randomUUID() + "@prov.local";
        mockMvc.perform(post(provisioning + "/retry").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("adminEmail", newEmail, "adminPassword", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.tenantStatus").value("TRIAL"))
                .andExpect(jsonPath("$.attempts").value(2))
                .andExpect(jsonPath("$.adminEmail").value(newEmail));
        login(newEmail).andExpect(status().isOk());

        mockMvc.perform(post(provisioning + "/retry").header("Authorization", admin))
                .andExpect(status().isConflict());
    }

    @Test
    void onlyPlatformAdminsMayRetry() throws Exception {
        var viewer = access.platformUser("PLATFORM_VIEWER").bearer();
        var tenantAdmin = access.bearer("TENANT_ADMIN", access.newTenant());
        var url = "/api/platform/tenants/" + UUID.randomUUID() + "/provisioning";

        mockMvc.perform(post(url + "/retry").header("Authorization", viewer)).andExpect(status().isForbidden());
        mockMvc.perform(get(url).header("Authorization", tenantAdmin)).andExpect(status().isForbidden());
        mockMvc.perform(get(url).header("Authorization", viewer)).andExpect(status().isBadRequest());
    }

    private ResultActions createTenant(String bearer, String adminEmail) throws Exception {
        return mockMvc.perform(post("/api/platform/tenants").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "Prov " + UUID.randomUUID(), "plan", "STARTER", "adminEmail", adminEmail,
                        "adminFirstName", "Ada", "adminLastName", "Admin", "adminPassword", PASSWORD))));
    }

    private ResultActions login(String email) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", email, "password", PASSWORD))));
    }

    private String json(Map<String, ?> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}

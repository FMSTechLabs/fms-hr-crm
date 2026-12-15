package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.support.TestAccess;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.annotation.Import;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestAccess.class)
class VoiceProviderControllerIntegrationTest {

    private static final String BASE = "/api/tenant/voice/providers";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TestAccess access;

    private UUID tenant;
    private String admin;

    @BeforeEach
    void signIn() {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
    }

    private String createSandboxConfig(String auth, String name) throws Exception {
        var body = """
                {"name":"%s","providerType":"MOCK","webhookSecretRef":"VOICE_TEST_WEBHOOK_SECRET",
                 "credentialRef":"VOICE_TEST_API_KEY","enabled":true,"defaultConfig":true,
                 "settings":{"voice":"female-1"}}
                """.formatted(name);
        var result = mvc.perform(post(BASE).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.credentialConfigured").value(true))
                .andExpect(jsonPath("$.webhookSecretConfigured").value(true))
                .andExpect(jsonPath("$.integrationStatus").value("AVAILABLE"))
                .andExpect(content().string(not(containsString("test-api-key-value"))))
                .andExpect(content().string(not(containsString("test-webhook-secret-value"))))
                .andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    @Test
    void adminManagesProviderConfigurationsEndToEnd() throws Exception {
        var id = createSandboxConfig(admin, "Sandbox");

        mvc.perform(get(BASE).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].settings.voice").value("female-1"));

        mvc.perform(post(BASE + "/" + id + "/test").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.issues", empty()));

        mvc.perform(put(BASE + "/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false,\"maxConcurrentCalls\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.maxConcurrentCalls").value(3));

        mvc.perform(delete(BASE + "/" + id).header("Authorization", admin)).andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/" + id).header("Authorization", admin)).andExpect(status().isNotFound());
    }

    @Test
    void listsProviderTypesWithPendingStatus() throws Exception {
        mvc.perform(get(BASE + "/types").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[?(@.type=='MOCK')].status").value(contains("AVAILABLE")))
                .andExpect(jsonPath("$[?(@.type=='BOLNA')].status").value(contains("AVAILABLE")))
                .andExpect(jsonPath("$[?(@.type=='GNANI')].status").value(contains("PENDING")));
    }

    @Test
    void pendingProviderCanBeConfiguredButIsNotReady() throws Exception {
        var result = mvc.perform(post(BASE).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sarvam\",\"providerType\":\"SARVAM\",\"enabled\":true}"))
                .andExpect(status().isCreated()).andReturn();
        String id = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");

        mvc.perform(post(BASE + "/" + id + "/test").header("Authorization", admin))
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.integrationStatus").value("PENDING"));
    }

    @Test
    void validatesInput() throws Exception {
        mvc.perform(post(BASE).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"providerType\":\"MOCK\",\"credentialRef\":\"JWT_SECRET\",\"fromNumber\":\"98765\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("credentialRef")))
                .andExpect(jsonPath("$.message", containsString("fromNumber")));

        mvc.perform(post(BASE).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"providerType\":\"NOT_A_PROVIDER\"}"))
                .andExpect(status().isBadRequest());

        createSandboxConfig(admin, "Dup");
        mvc.perform(post(BASE).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"dup\",\"providerType\":\"MOCK\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void nonAdminsGet403AndAnonymousUsersGet401() throws Exception {
        mvc.perform(get(BASE).header("Authorization", access.bearer("TENANT_AGENT", tenant)))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/types").header("Authorization", access.bearer("TENANT_VIEWER", tenant)))
                .andExpect(status().isForbidden());
        mvc.perform(post(BASE).header("Authorization", access.bearer("TENANT_AGENT", tenant))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\",\"providerType\":\"MOCK\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
    }

    @Test
    void tenantsCannotSeeEachOthersConfigurations() throws Exception {
        var id = createSandboxConfig(admin, "Private");
        var otherAdmin = access.bearer("TENANT_ADMIN", access.newTenant());

        mvc.perform(get(BASE + "/" + id).header("Authorization", otherAdmin)).andExpect(status().isNotFound());
        mvc.perform(delete(BASE + "/" + id).header("Authorization", otherAdmin)).andExpect(status().isNotFound());
        mvc.perform(get(BASE).header("Authorization", otherAdmin)).andExpect(jsonPath("$", empty()));
    }
}

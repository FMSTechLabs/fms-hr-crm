package com.fms.hr_crm.tenant.voice.controller;

import com.jayway.jsonpath.JsonPath;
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

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestAccess.class)
class VoiceCostControllerIntegrationTest {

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

    private String json(String method, String url, String body, int expectedStatus) throws Exception {
        var builder = switch (method) {
            case "POST" -> post(url);
            case "PUT" -> put(url);
            default -> get(url);
        };
        return mvc.perform(builder.header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
    }

    private String pricing(String providerId, String from) {
        return """
                {"providerConfigId":"%s","effectiveFrom":"%s","currency":"INR",
                 "aiRatePerMinute":6.00,"aiBillingIntervalSec":60,
                 "telephonyRatePerInterval":0.50,"telephonyBillingIntervalSec":60,
                 "roundingMode":"UP","taxPercent":18}
                """.formatted(providerId, from);
    }

    @Test
    void configuresPricingAndEstimatesACall() throws Exception {
        String providerId = JsonPath.read(json("POST", "/api/tenant/voice/providers",
                "{\"name\":\"Sandbox\",\"providerType\":\"MOCK\"}", 201), "$.id");

        String costId = JsonPath.read(json("POST", "/api/tenant/voice/costs", pricing(providerId, "2026-01-01"), 201), "$.id");

        json("POST", "/api/tenant/voice/costs", pricing(providerId, "2026-06-01"), 409);

        mvc.perform(get("/api/tenant/voice/costs").param("providerConfigId", providerId).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));

        // 30 seconds on per-minute billing = one full minute: (6.00 + 0.50) * 1.18 = 7.67
        mvc.perform(post("/api/tenant/voice/costs/estimate").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"costConfigurationId\":\"" + costId + "\",\"durationSeconds\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiBillableSeconds").value(60))
                .andExpect(jsonPath("$.total").value(7.67));
    }

    @Test
    void rejectsPricingForUnknownProviderAndNonAdmins() throws Exception {
        json("POST", "/api/tenant/voice/costs", pricing(UUID.randomUUID().toString(), "2026-01-01"), 404);
        mvc.perform(get("/api/tenant/voice/costs").header("Authorization", access.bearer("TENANT_AGENT", tenant)))
                .andExpect(status().isForbidden());
    }
}

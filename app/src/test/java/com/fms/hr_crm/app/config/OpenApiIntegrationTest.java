package com.fms.hr_crm.app.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Every area of the API is described, with the bearer token scheme, and the docs need no login. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiIntegrationTest {

    @Autowired private MockMvc mvc;

    @Test
    void eachGroupDescribesItsEndpoints() throws Exception {
        mvc.perform(get("/v3/api-docs/1-auth")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths", hasKey("/auth/login")))
                .andExpect(jsonPath("$.components.securitySchemes.bearer-jwt.scheme").value("bearer"));
        mvc.perform(get("/v3/api-docs/2-tenant")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths", hasKey("/api/tenant/agent/leads/{id}/ai-insight")))
                .andExpect(jsonPath("$.paths", hasKey("/api/tenant/voice/campaigns")));
        mvc.perform(get("/v3/api-docs/3-platform")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths", hasKey("/api/platform/tenants")));
        mvc.perform(get("/v3/api-docs/4-public")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths", hasKey("/api/public/plans")));
        mvc.perform(get("/v3/api-docs/5-notifications")).andExpect(status().isOk());
    }

    @Test
    void swaggerUiIsServed() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}

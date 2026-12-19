package com.fms.hr_crm.app.config;

import com.fms.hr_crm.common.security.SecurityHeaders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Probes, security headers on every chain, and metrics that only a scraper with the token can read. */
@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability(tracing = false)
@ActiveProfiles("test")
@TestPropertySource(properties = "app.metrics.token=scrape-token-for-tests")
class ProductionReadinessIntegrationTest {

    @Autowired private MockMvc mvc;

    @Test
    void livenessAndReadinessProbesAreOpen() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void everyChainSendsTheSecurityHeaders() throws Exception {
        for (var url : new String[]{"/api/tenant/agent/leads", "/api/platform/tenants", "/api/notifications"}) {
            mvc.perform(get(url))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("Content-Security-Policy", SecurityHeaders.API_CSP))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"))
                    .andExpect(header().string("Permissions-Policy", containsString("camera=()")));
        }
        mvc.perform(post("/auth/login").contentType("application/json").content("{}"))
                .andExpect(header().string("Content-Security-Policy", SecurityHeaders.API_CSP));
        mvc.perform(get("/api/public/plans")).andExpect(header().string("X-Frame-Options", "DENY"));
    }

    @Test
    void everyResponseCarriesARequestId() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(header().string("X-Request-Id", org.hamcrest.Matchers.hasLength(36)));
        mvc.perform(get("/api/tenant/agent/leads").header("X-Request-Id", "edge-abc12345"))
                .andExpect(header().string("X-Request-Id", "edge-abc12345"));
        mvc.perform(get("/api/tenant/agent/leads").header("X-Request-Id", "no good"))
                .andExpect(header().string("X-Request-Id", org.hamcrest.Matchers.not("no good")));
    }

    @Test
    void metricsNeedTheScrapeToken() throws Exception {
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/metrics").header("Authorization", "Bearer wrong")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").header("Authorization", "Bearer scrape-token-for-tests"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")));
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }
}

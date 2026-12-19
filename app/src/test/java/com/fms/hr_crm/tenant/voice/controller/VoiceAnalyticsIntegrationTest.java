package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.support.TestAccess;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.voice.jobs.VoiceJobWorker;
import com.fms.hr_crm.tenant.voice.support.MutableClock;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The AI calling dashboard and the AI call results report, from real sandbox calls. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({VoiceAnalyticsIntegrationTest.ClockConfig.class, TestAccess.class})
class VoiceAnalyticsIntegrationTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now());
        }
    }

    @Autowired private MockMvc mvc;
    @Autowired private MutableClock clock;
    @Autowired private VoiceJobWorker worker;
    @Autowired private LeadRepository leads;
    @Autowired private TestAccess access;

    private UUID tenant;
    private UUID agentId;
    private String agent;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
        var login = access.tenantUser("SALES_AGENT", tenant);
        agentId = login.userId();
        agent = login.bearer();
        mvc.perform(post("/api/tenant/voice/providers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Sandbox","providerType":"MOCK","webhookSecretRef":"VOICE_TEST_WEBHOOK_SECRET",
                                 "enabled":true,"defaultConfig":true}
                                """))
                .andExpect(status().isCreated());
    }

    private void call(String phone, UUID agent) throws Exception {
        var leadId = TenantContext.callAs(tenant, () -> leads.save(Lead.builder().tenantId(tenant).firstName("L")
                .phone(phone).assignedAgentId(agent).build()).getId());
        mvc.perform(post("/api/tenant/voice/calls").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"leadId\":\"" + leadId + "\"}"))
                .andExpect(status().isAccepted());
        worker.runDueJobs();
        for (int i = 0; i < 4; i++) {
            clock.advance(Duration.ofMinutes(5));
            for (int j = 0; j < 20 && worker.runDueJobs() > 0; j++) {
                // run everything due
            }
        }
    }

    @Test
    void theDashboardAndReportCountTheCallsEachPersonMaySee() throws Exception {
        call("98765 43211", agentId);   // HOT
        call("98765 43216", agentId);   // NO_ANSWER
        call("98765 43213", null);      // COLD, not the agent's lead

        mvc.perform(get("/api/tenant/voice/calls/analytics").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.calls").value(3))
                .andExpect(jsonPath("$.totals.connected").value(2))
                .andExpect(jsonPath("$.totals.hotOrAppointment").value(1))
                .andExpect(jsonPath("$.daily.length()").value(30));
        mvc.perform(get("/api/tenant/voice/calls/analytics").header("Authorization", agent))
                .andExpect(jsonPath("$.totals.calls").value(2));
        var report = mvc.perform(get("/api/tenant/admin/reports/AI_CALL_OUTCOMES").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns[0]").value("Result"))
                .andReturn().getResponse().getContentAsString();
        java.util.List<java.util.List<Object>> rows = JsonPath.read(report, "$.rows");
        assertThat(rows.get(rows.size() - 1)).startsWith("Total", 3);
        assertThat(rows).extracting(r -> r.get(0)).contains("Hot", "Cold", "No answer");
        mvc.perform(get("/api/tenant/voice/calls/analytics").param("from", "2026-12-10").param("to", "2026-12-01")
                        .header("Authorization", admin))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/tenant/voice/calls/analytics").header("Authorization", access.bearer("FINANCE_USER", tenant)))
                .andExpect(status().isForbidden());
    }
}

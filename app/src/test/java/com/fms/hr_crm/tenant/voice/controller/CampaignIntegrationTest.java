package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.support.TestAccess;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.voice.campaign.CampaignSweep;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A sandbox campaign from preview to completion: concurrency, retries of unanswered calls, skips and controls. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({CampaignIntegrationTest.ClockConfig.class, TestAccess.class})
class CampaignIntegrationTest {

    private static final String CAMPAIGNS = "/api/tenant/voice/campaigns";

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
    @Autowired private CampaignSweep sweep;
    @Autowired private LeadRepository leads;
    @Autowired private TestAccess access;

    private UUID tenant;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
        mvc.perform(post("/api/tenant/voice/providers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Sandbox","providerType":"MOCK","webhookSecretRef":"VOICE_TEST_WEBHOOK_SECRET",
                                 "enabled":true,"defaultConfig":true}
                                """))
                .andExpect(status().isCreated());
    }

    private void lead(String phone, String source) {
        TenantContext.callAs(tenant, () -> leads.save(Lead.builder().tenantId(tenant).firstName("L").phone(phone)
                .source(source).build()));
    }

    private void minutes(int n) {
        for (int i = 0; i < n; i++) {
            clock.advance(Duration.ofMinutes(1));
            sweep.run();
            for (int j = 0; j < 20 && worker.runDueJobs() > 0; j++) {
                // run everything due
            }
        }
    }

    @Test
    void aCampaignCallsItsLeadsRetriesTheUnansweredAndCompletes() throws Exception {
        lead("98765 43212", "Expo");   // WARM
        lead("98765 43213", "Expo");   // COLD
        lead("98765 43216", "Expo");   // NO_ANSWER, retried then exhausted
        lead(null, "Expo");            // skipped: no phone
        lead("98765 43219", "Website"); // not in the filter

        var filter = "{\"source\":\"expo\"}";
        mvc.perform(post(CAMPAIGNS + "/preview").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content(filter))
                .andExpect(jsonPath("$.matched").value(4))
                .andExpect(jsonPath("$.callable").value(3))
                .andExpect(jsonPath("$.skipped[0].reason").value("No valid phone number"));
        var created = mvc.perform(post(CAMPAIGNS).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Expo follow-up\",\"maxConcurrentCalls\":2,\"maxAttempts\":2,\"retryAfterMinutes\":15,\"filter\":" + filter + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.counts.pending").value(3))
                .andExpect(jsonPath("$.counts.skipped").value(1))
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        minutes(2);
        mvc.perform(get(CAMPAIGNS + "/" + id).header("Authorization", admin)).andExpect(jsonPath("$.counts.calling").value(0));

        mvc.perform(post(CAMPAIGNS + "/" + id + "/start").header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("RUNNING"));
        sweep.run();
        mvc.perform(get(CAMPAIGNS + "/" + id).header("Authorization", admin)).andExpect(jsonPath("$.counts.calling").value(2));

        minutes(60);
        mvc.perform(get(CAMPAIGNS + "/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.counts.done").value(2))
                .andExpect(jsonPath("$.counts.exhausted").value(1));
        mvc.perform(get(CAMPAIGNS + "/" + id + "/leads").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.status=='EXHAUSTED')].attempts").value(2))
                .andExpect(jsonPath("$[?(@.status=='DONE')].lastOutcome", org.hamcrest.Matchers.containsInAnyOrder("WARM", "COLD")));
        mvc.perform(get("/api/tenant/voice/calls").param("size", "50").header("Authorization", admin))
                .andExpect(jsonPath("$.totalElements").value(4));
    }

    @Test
    void pausedAndStoppedCampaignsPlaceNoCallsAndAgentsCannotManageThem() throws Exception {
        lead("98765 43212", "Expo");
        var created = mvc.perform(post(CAMPAIGNS).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"C\",\"filter\":{}}"))
                .andExpect(status().isCreated()).andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mvc.perform(post(CAMPAIGNS + "/" + id + "/start").header("Authorization", admin)).andExpect(status().isOk());
        mvc.perform(post(CAMPAIGNS + "/" + id + "/pause").header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("PAUSED"));
        minutes(3);
        mvc.perform(get(CAMPAIGNS + "/" + id).header("Authorization", admin)).andExpect(jsonPath("$.counts.pending").value(1));
        mvc.perform(post(CAMPAIGNS + "/" + id + "/stop").header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("STOPPED"));
        mvc.perform(post(CAMPAIGNS + "/" + id + "/resume").header("Authorization", admin)).andExpect(status().isConflict());
        mvc.perform(get(CAMPAIGNS).header("Authorization", access.bearer("SALES_AGENT", tenant))).andExpect(status().isForbidden());
    }
}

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

/** Sandbox calls end and their outcome lands on the lead: contact, interest, follow-up task, do-not-call. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({CallOutcomeIntegrationTest.ClockConfig.class, TestAccess.class})
class CallOutcomeIntegrationTest {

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
    @Autowired private TaskRepository tasks;
    @Autowired private TestAccess access;

    private UUID tenant;
    private UUID agentId;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
        agentId = access.tenantUser("SALES_AGENT", tenant).userId();
        mvc.perform(post("/api/tenant/voice/providers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Sandbox","providerType":"MOCK","webhookSecretRef":"VOICE_TEST_WEBHOOK_SECRET",
                                 "enabled":true,"defaultConfig":true}
                                """))
                .andExpect(status().isCreated());
    }

    private <T> T inTenant(Supplier<T> work) {
        return TenantContext.callAs(tenant, work);
    }

    private UUID lead(String phone) {
        return inTenant(() -> leads.save(Lead.builder().tenantId(tenant).firstName("Priya").lastName("Sharma")
                .phone(phone).assignedAgentId(agentId).build()).getId());
    }

    private String call(UUID leadId) throws Exception {
        var result = mvc.perform(post("/api/tenant/voice/calls").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"leadId\":\"" + leadId + "\"}"))
                .andExpect(status().isAccepted()).andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        clock.advance(Duration.ZERO);
        worker.runDueJobs();
        for (int i = 0; i < 4; i++) {
            clock.advance(Duration.ofMinutes(5));
            for (int j = 0; j < 20 && worker.runDueJobs() > 0; j++) {
                // run everything due
            }
        }
        return id;
    }

    @Test
    void aCallbackRequestContactsTheLeadAndCreatesOneFollowUpTask() throws Exception {
        var leadId = lead("98765 43215"); // 5 → CALLBACK_REQUESTED
        var callId = call(leadId);

        mvc.perform(get("/api/tenant/voice/calls/" + callId).header("Authorization", admin))
                .andExpect(jsonPath("$.call.status").value("COMPLETED"))
                .andExpect(jsonPath("$.analysis.classification").value("CALLBACK_REQUESTED"))
                .andExpect(jsonPath("$.analysis.callback_requested_for").value("tomorrow 18:00"));
        mvc.perform(get("/api/tenant/agent/leads/" + leadId).header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("CONTACTED"))
                .andExpect(jsonPath("$.aiCallCount").value(1))
                .andExpect(jsonPath("$.doNotCall").value(false));
        var followUps = inTenant(() -> tasks.findAllByTenantIdAndEntityTypeAndEntityId(tenant, "LEAD", leadId));
        assertThat(followUps).hasSize(1);
        assertThat(followUps.get(0).getTitle()).isEqualTo("Call back Priya Sharma");
        assertThat(followUps.get(0).getAssignedToId()).isEqualTo(agentId);
    }

    @Test
    void anOptOutStopsFurtherCallsUntilSomeoneClearsIt() throws Exception {
        var leadId = lead("98765 43214"); // 4 → NOT_INTERESTED, opted out
        call(leadId);

        mvc.perform(get("/api/tenant/agent/leads/" + leadId).header("Authorization", admin))
                .andExpect(jsonPath("$.interestLevel").value("NOT_INTERESTED"))
                .andExpect(jsonPath("$.doNotCall").value(true));
        clock.advance(Duration.ofHours(1));
        mvc.perform(post("/api/tenant/voice/calls").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"leadId\":\"" + leadId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("do not call")));

        mvc.perform(put("/api/tenant/agent/leads/" + leadId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"doNotCall\":false}"))
                .andExpect(status().isOk());
        assertThat(inTenant(() -> leads.findById(leadId).orElseThrow()).isDoNotCall()).isFalse();
        assertThat(inTenant(() -> leads.findById(leadId).orElseThrow()).getStatus()).isEqualTo(LeadStatus.CONTACTED);
    }
}

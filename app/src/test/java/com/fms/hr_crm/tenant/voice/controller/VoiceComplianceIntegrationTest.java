package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.support.TestAccess;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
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

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The do-not-call list and calling hours stop AI calls; opt-outs learned on a call land on the list. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({VoiceComplianceIntegrationTest.ClockConfig.class, TestAccess.class})
class VoiceComplianceIntegrationTest {

    private static final String DNC = "/api/tenant/voice/compliance/do-not-call";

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

    private UUID lead(String phone) {
        return TenantContext.callAs(tenant, () -> leads.save(Lead.builder().tenantId(tenant).firstName("Ravi")
                .phone(phone).build()).getId());
    }

    private org.springframework.test.web.servlet.ResultActions call(UUID leadId) throws Exception {
        return mvc.perform(post("/api/tenant/voice/calls").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"leadId\":\"" + leadId + "\"}"));
    }

    @Test
    void numbersOnTheListAreNeverCalled() throws Exception {
        var added = mvc.perform(post(DNC).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"98765 43211\",\"reason\":\"DND\",\"note\":\"On the national register\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value("+919876543211"))
                .andReturn();
        call(lead("+91 98765 43211")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("do-not-call")));
        mvc.perform(post(DNC).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"9876543211\"}")).andExpect(status().isBadRequest());

        String id = JsonPath.read(added.getResponse().getContentAsString(), "$.id");
        mvc.perform(delete(DNC + "/" + id).header("Authorization", admin)).andExpect(status().isNoContent());
        call(lead("+91 98765 43211")).andExpect(status().isAccepted());
    }

    @Test
    void callsOutsideTheAgencysHoursAreRefused() throws Exception {
        var today = clock.instant().atZone(ZoneOffset.UTC).getDayOfWeek();
        var otherDays = Arrays.stream(DayOfWeek.values()).filter(d -> d != today)
                .map(d -> "\"" + d.name().substring(0, 3) + "\"").collect(Collectors.joining(","));
        mvc.perform(put("/api/tenant/voice/compliance/rules").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"windowStart\":\"00:00\",\"windowEnd\":\"00:00\",\"callingDays\":[" + otherDays
                                + "],\"recordingRetentionDays\":90}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.callingDays.length()").value(6));
        call(lead("98765 43212")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("AI calls are allowed")));
        mvc.perform(get("/api/tenant/voice/compliance/rules").header("Authorization", access.bearer("SALES_AGENT", tenant)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anOptOutPutsTheNumberOnTheList() throws Exception {
        call(lead("98765 43214")).andExpect(status().isAccepted()); // 4 → opted out
        for (int i = 0; i < 4; i++) {
            clock.advance(Duration.ofMinutes(5));
            for (int j = 0; j < 20 && worker.runDueJobs() > 0; j++) {
                // run everything due
            }
        }
        mvc.perform(get(DNC).header("Authorization", admin))
                .andExpect(jsonPath("$[*].reason", hasItem("OPT_OUT")))
                .andExpect(jsonPath("$[*].phone", hasItem("+919876543214")));
    }
}

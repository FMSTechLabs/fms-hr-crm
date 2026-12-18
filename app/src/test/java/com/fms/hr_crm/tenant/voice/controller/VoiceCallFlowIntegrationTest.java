package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.voice.jobs.VoiceJobWorker;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus;
import com.fms.hr_crm.tenant.voice.provider.mock.MockVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallEventRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceJobRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceProviderConfigService;
import com.fms.hr_crm.tenant.voice.support.MutableClock;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.support.TestAccess;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.net.URI;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sandbox end-to-end: start a call from the API, let the background worker dial it, deliver the sandbox
 * provider's signed webhooks, and check history, details, duplicates and access rules. No real calls.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({VoiceCallFlowIntegrationTest.ClockConfig.class, TestAccess.class})
class VoiceCallFlowIntegrationTest {

    private static final String CALLS = "/api/tenant/voice/calls";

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
    @Autowired private LeadRepository leadRepository;
    @Autowired private VoiceCallRepository callRepository;
    @Autowired private VoiceCallEventRepository eventRepository;
    @Autowired private VoiceJobRepository jobRepository;
    @Autowired private MockVoiceProviderAdapter mockAdapter;
    @Autowired private VoiceProviderConfigService configService;
    @Autowired private TestAccess access;

    private UUID tenant;
    private UUID agentId;
    private String admin;
    private String agent;
    private String otherAgent;
    private String configId;
    private String webhookPath;

    @BeforeEach
    void setUp() throws Exception {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
        var agentLogin = access.tenantUser("TENANT_AGENT", tenant);
        agentId = agentLogin.userId();
        agent = agentLogin.bearer();
        otherAgent = access.bearer("TENANT_AGENT", tenant);
        var result = mvc.perform(post("/api/tenant/voice/providers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Sandbox","providerType":"MOCK","webhookSecretRef":"VOICE_TEST_WEBHOOK_SECRET",
                                 "enabled":true,"defaultConfig":true}
                                """))
                .andExpect(status().isCreated()).andReturn();
        configId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        String webhookUrl = JsonPath.read(result.getResponse().getContentAsString(), "$.webhookUrl");
        webhookPath = URI.create(webhookUrl).getPath();
        mvc.perform(post("/api/tenant/voice/costs").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"providerConfigId":"%s","effectiveFrom":"%s","currency":"INR","aiRatePerMinute":6,
                                 "aiBillingIntervalSec":60,"telephonyRatePerInterval":0.5,"telephonyBillingIntervalSec":60,
                                 "roundingMode":"UP","taxPercent":18}
                                """.formatted(configId, LocalDate.now().minusDays(2))))
                .andExpect(status().isCreated());
    }

    /** Repositories and services called straight from the test need the tenant, as a request or job would have. */
    private <T> T inTenant(Supplier<T> work) {
        return TenantContext.callAs(tenant, work);
    }

    private UUID lead(String phone, UUID assignedAgent) {
        return inTenant(() -> leadRepository.save(Lead.builder().tenantId(tenant).firstName("Priya").lastName("Sharma")
                .phone(phone).assignedAgentId(assignedAgent).build()).getId());
    }

    private MockHttpServletRequestBuilder startCall(String auth, UUID leadId) {
        return post(CALLS).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"leadId\":\"" + leadId + "\"}");
    }

    private String startedCallId(String auth, UUID leadId) throws Exception {
        var result = mvc.perform(startCall(auth, leadId)).andExpect(status().isAccepted()).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    /** Fast-forwards time and runs every job that becomes due. */
    private void runFor(Duration duration) {
        clock.advance(duration);
        for (int i = 0; i < 20 && worker.runDueJobs() > 0; i++) {
            // keep going until nothing is due
        }
    }

    @Test
    void answeredSandboxCallIsTrackedEndToEnd() throws Exception {
        var leadId = lead("98765 43211", agentId); // last digit 1 → HOT sandbox scenario
        var first = mvc.perform(startCall(admin, leadId).header("Idempotency-Key", "click-1"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.phoneMasked").value(not(containsString("43211"))))
                .andExpect(jsonPath("$.leadName").value("Priya Sharma"))
                .andReturn();
        String callId = JsonPath.read(first.getResponse().getContentAsString(), "$.id");

        mvc.perform(startCall(admin, leadId).header("Idempotency-Key", "click-1"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.id").value(callId));
        mvc.perform(startCall(admin, leadId))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("already in progress")));

        runFor(Duration.ZERO);
        mvc.perform(get(CALLS + "/" + callId).header("Authorization", admin))
                .andExpect(jsonPath("$.call.status").value("DIALING"));

        runFor(Duration.ofMinutes(10));
        mvc.perform(get(CALLS + "/" + callId).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.call.status").value("COMPLETED"))
                .andExpect(jsonPath("$.call.outcome").value("HOT"))
                .andExpect(jsonPath("$.call.durationSec").value(185))
                .andExpect(jsonPath("$.call.estimatedCost").value(30.68))
                .andExpect(jsonPath("$.call.costCurrency").value("INR"))
                .andExpect(jsonPath("$.recordingUrl", startsWith("https://sandbox.invalid/")))
                .andExpect(jsonPath("$.transcript", not(empty())))
                .andExpect(jsonPath("$.events[*].eventType", hasItems("STATUS_CHANGED", "TRANSCRIPT_READY", "RECORDING_READY")))
                .andExpect(jsonPath("$.events[*].status", hasItems("QUEUED", "DIALING", "RINGING", "IN_PROGRESS", "COMPLETED")));
        assertThat(inTenant(() -> jobRepository.countByStatus(VoiceJobStatus.DEAD))).isZero();

        // A provider retrying an already delivered webhook changes nothing.
        var call = inTenant(() -> callRepository.findById(UUID.fromString(callId)).orElseThrow());
        var eventsBefore = inTenant(() -> eventRepository.findAllByCallIdOrderByOccurredAtAscCreatedAtAsc(call.getId()).size());
        var context = inTenant(() -> configService.resolveContext(tenant, UUID.fromString(configId)));
        var replay = mockAdapter.renderWebhook(context, mockAdapter.plannedEvents(call.getProviderCallId()).get(2));
        assertThat(webhookPath).startsWith("/api/tenant/voice/webhooks/mock/").doesNotContain(configId);
        var request = post(webhookPath).contentType(MediaType.APPLICATION_JSON).content(replay.body());
        replay.headers().forEach(request::header);
        mvc.perform(request).andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(0)).andExpect(jsonPath("$.duplicates").value(1));
        assertThat(inTenant(() -> eventRepository.findAllByCallIdOrderByOccurredAtAscCreatedAtAsc(call.getId()))).hasSize(eventsBefore);

        // Tampered webhooks are rejected without a JWT being involved.
        var forged = post(webhookPath).contentType(MediaType.APPLICATION_JSON)
                .content(replay.body().replaceFirst("\\{", "{\"forged\":true,"));
        replay.headers().forEach(forged::header);
        mvc.perform(forged).andExpect(status().isUnauthorized());

        // The assigned agent sees the call; another agent does not.
        mvc.perform(get(CALLS).param("leadId", leadId.toString()).header("Authorization", agent))
                .andExpect(jsonPath("$.content", hasSize(1)));
        mvc.perform(get(CALLS).header("Authorization", otherAgent)).andExpect(jsonPath("$.content", hasSize(0)));
        mvc.perform(get(CALLS + "/" + callId).header("Authorization", otherAgent)).andExpect(status().isNotFound());
    }

    @Test
    void unansweredCallEndsAsNoAnswer() throws Exception {
        var callId = startedCallId(agent, lead("9876543216", agentId)); // digit 6 → no answer
        runFor(Duration.ZERO);
        runFor(Duration.ofMinutes(5));
        mvc.perform(get(CALLS + "/" + callId).header("Authorization", agent))
                .andExpect(jsonPath("$.call.status").value("NO_ANSWER"))
                .andExpect(jsonPath("$.call.answeredAt").doesNotExist())
                .andExpect(jsonPath("$.transcript", empty()));
    }

    @Test
    void failedProviderCallIsRecorded() throws Exception {
        var callId = startedCallId(admin, lead("9876543219", null)); // digit 9 → provider failure
        runFor(Duration.ZERO);
        runFor(Duration.ofMinutes(5));
        mvc.perform(get(CALLS + "/" + callId).header("Authorization", admin))
                .andExpect(jsonPath("$.call.status").value("FAILED"));
    }

    @Test
    void queuedCallCanBeStoppedBeforeDialling() throws Exception {
        var callId = startedCallId(admin, lead("9876543212", null));
        mvc.perform(post(CALLS + "/" + callId + "/terminate").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        runFor(Duration.ofMinutes(5));
        mvc.perform(get(CALLS + "/" + callId).header("Authorization", admin))
                .andExpect(jsonPath("$.call.status").value("CANCELLED"));
        mvc.perform(post(CALLS + "/" + callId + "/terminate").header("Authorization", admin))
                .andExpect(status().isConflict());
    }

    @Test
    void enforcesWhoMayCallWhom() throws Exception {
        var othersLead = lead("9876543212", UUID.randomUUID());
        mvc.perform(startCall(agent, othersLead)).andExpect(status().isForbidden());
        mvc.perform(startCall(access.bearer("TENANT_VIEWER", tenant), othersLead)).andExpect(status().isForbidden());
        mvc.perform(post(CALLS).contentType(MediaType.APPLICATION_JSON).content("{\"leadId\":\"" + othersLead + "\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(startCall(admin, lead("12345", null)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("phone")));
        mvc.perform(startCall(admin, UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(startCall(access.bearer("TENANT_ADMIN", access.newTenant()), othersLead)).andExpect(status().isNotFound());
    }

    @Test
    void webhookForUnknownConfigIsRejected() throws Exception {
        mvc.perform(post("/api/tenant/voice/webhooks/mock/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        // the configuration id itself is not a valid webhook address
        mvc.perform(post("/api/tenant/voice/webhooks/mock/" + configId).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(webhookPath.replace("/mock/", "/bolna/")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}

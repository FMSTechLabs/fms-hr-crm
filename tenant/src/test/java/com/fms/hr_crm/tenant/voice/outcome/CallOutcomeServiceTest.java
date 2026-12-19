package com.fms.hr_crm.tenant.voice.outcome;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.notify.TenantNotifier;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CallOutcomeServiceTest {

    private final LeadRepository leads = mock(LeadRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final VoiceLeadActionRepository actions = mock(VoiceLeadActionRepository.class);
    private final TenantNotifier notifier = mock(TenantNotifier.class);
    private final com.fms.hr_crm.tenant.voice.compliance.ComplianceService compliance = mock(com.fms.hr_crm.tenant.voice.compliance.ComplianceService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T10:00:00Z"), ZoneOffset.UTC);
    private final io.micrometer.core.instrument.simple.SimpleMeterRegistry meters = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
    private final CallOutcomeService service = new CallOutcomeService(leads, tasks, actions, notifier, compliance,
            mock(com.fms.hr_crm.tenant.voice.campaign.CampaignProgress.class),
            mock(com.fms.hr_crm.tenant.ai.LeadInsightService.class), new ObjectMapper(), clock, meters);

    private final UUID tenant = UUID.randomUUID();
    private final UUID agent = UUID.randomUUID();
    private final Set<String> done = new HashSet<>();
    private Lead lead;

    @BeforeEach
    void setUp() {
        lead = Lead.builder().id(UUID.randomUUID()).tenantId(tenant).firstName("Priya").lastName("Sharma")
                .status(LeadStatus.NEW).assignedAgentId(agent).build();
        when(leads.findByIdAndTenantId(lead.getId(), tenant)).thenReturn(Optional.of(lead));
        when(tasks.save(any())).thenAnswer(i -> { Task t = i.getArgument(0); t.setId(UUID.randomUUID()); return t; });
        when(actions.existsByCallIdAndActionType(any(), anyString())).thenAnswer(i -> done.contains(i.getArgument(1, String.class)));
        when(actions.save(any())).thenAnswer(i -> { done.add(i.getArgument(0, VoiceLeadAction.class).getActionType()); return i.getArgument(0); });
    }

    private VoiceCall call(VoiceCallStatus status, String outcome, String analysis) {
        return VoiceCall.builder().id(UUID.randomUUID()).tenantId(tenant).leadId(lead.getId()).status(status)
                .outcome(outcome).analysisJson(analysis).endedAt(Instant.parse("2026-12-19T09:55:00Z"))
                .summary("Busy, call tomorrow").build();
    }

    @Test
    void aCallbackCountsContactsCreatesOneTaskAndNotifiesOnceEvenWhenReplayed() {
        var call = call(VoiceCallStatus.COMPLETED, "CALLBACK_REQUESTED",
                "{\"classification\":\"CALLBACK_REQUESTED\",\"callback_requested_for\":\"tomorrow 18:00\"}");

        service.process(call);
        service.process(call);

        assertThat(lead.getAiCallCount()).isEqualTo(1);
        assertThat(lead.getAiLastCallAt()).isEqualTo(Instant.parse("2026-12-19T09:55:00Z"));
        assertThat(lead.getStatus()).isEqualTo(LeadStatus.CONTACTED);
        assertThat(lead.getInterestLevel()).isNull();
        var task = ArgumentCaptor.forClass(Task.class);
        verify(tasks, times(1)).save(task.capture());
        assertThat(task.getValue().getTitle()).isEqualTo("Call back Priya Sharma");
        assertThat(task.getValue().getDueDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(task.getValue().getAssignedToId()).isEqualTo(agent);
        assertThat(task.getValue().getDescription()).contains("tomorrow 18:00");
        verify(notifier, times(1)).notify(eq(tenant), eq(agent), eq("AI_CALL_RESULT"),
                eq("AI call with Priya Sharma: Callback requested"), eq("Busy, call tomorrow"), contains(call.getId().toString()));
        org.assertj.core.api.Assertions.assertThat(meters.find("hrcrm.voice.calls.finished").counters()).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(meters.find("hrcrm.voice.calls.finished").counter().count()).isEqualTo(1.0);
    }

    @Test
    void anOptOutMarksDoNotCallAndKeepsTheInterestLevel() {
        lead.setStatus(LeadStatus.NEGOTIATION);
        service.process(call(VoiceCallStatus.COMPLETED, "NOT_INTERESTED", "{\"opted_out\":\"true\"}"));
        assertThat(lead.isDoNotCall()).isTrue();
        assertThat(lead.getInterestLevel()).isEqualTo("NOT_INTERESTED");
        assertThat(lead.getStatus()).isEqualTo(LeadStatus.NEGOTIATION); // never moved back
        verifyNoInteractions(tasks);
    }

    @Test
    void hotLeadsGetASiteVisitTaskForToday() {
        service.process(call(VoiceCallStatus.COMPLETED, "HOT", "{\"appointment_requested\":\"true\"}"));
        var task = ArgumentCaptor.forClass(Task.class);
        verify(tasks).save(task.capture());
        assertThat(task.getValue().getTitle()).isEqualTo("Book a site visit with Priya Sharma");
        assertThat(task.getValue().getDueDate()).isEqualTo(LocalDate.of(2026, 12, 19));
        assertThat(lead.getInterestLevel()).isEqualTo("HOT");
    }

    @Test
    void unansweredAndInvalidCallsAreCountedButDoNotContact() {
        service.process(call(VoiceCallStatus.NO_ANSWER, null, null));
        assertThat(lead.getStatus()).isEqualTo(LeadStatus.NEW);
        assertThat(lead.getAiCallCount()).isEqualTo(1);
        verify(notifier).notify(eq(tenant), eq(agent), eq("AI_CALL_RESULT"), eq("AI call with Priya Sharma: no answer"), any(), any());

        done.clear();
        service.process(call(VoiceCallStatus.INVALID_NUMBER, null, "not json"));
        assertThat(lead.isDoNotCall()).isTrue();
    }

    @Test
    void aCompletedCallWaitsForItsAnalysisBeforeNotifyingAndUnfinishedCallsAreIgnored() {
        service.process(call(VoiceCallStatus.COMPLETED, null, null));
        verifyNoInteractions(notifier);
        service.process(call(VoiceCallStatus.IN_PROGRESS, "HOT", null));
        assertThat(lead.getAiCallCount()).isEqualTo(1);

        when(leads.findByIdAndTenantId(lead.getId(), tenant)).thenReturn(Optional.empty());
        service.process(call(VoiceCallStatus.COMPLETED, "HOT", null));
        verify(leads, times(1)).save(any());
    }

    @Test
    void outcomesAreReadFromTheAnalysis() {
        var o = CallOutcome.of(null, java.util.Map.of("classification", "warm", "do_not_call", "yes"));
        assertThat(o.classification()).isEqualTo("WARM");
        assertThat(o.optedOut()).isTrue();
        assertThat(o.label()).isEqualTo("Warm lead");
        assertThat(CallOutcome.of("SOMETHING_ELSE", java.util.Map.of()).label()).isEqualTo("Something else");
        assertThat(CallOutcome.of(" ", java.util.Map.of()).known()).isFalse();
    }
}

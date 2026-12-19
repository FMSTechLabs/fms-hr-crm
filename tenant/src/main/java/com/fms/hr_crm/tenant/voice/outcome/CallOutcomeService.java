package com.fms.hr_crm.tenant.voice.outcome;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import com.fms.hr_crm.tenant.notify.TenantNotifier;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

/**
 * Carries what a finished AI call learned into the CRM: call count, interest level, first contact, do-not-call,
 * a follow-up task and a notice to the lead's agent. Runs in the call's own transaction, so either the call update
 * and its effects are all saved or none are. Each one-off effect is recorded in {@code voice_lead_actions} and never
 * repeats; the interest level follows the latest analysis.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CallOutcomeService {

    static final String COUNTED = "CALL_COUNTED";
    static final String DO_NOT_CALL = "DO_NOT_CALL";
    static final String FOLLOW_UP_TASK = "FOLLOW_UP_TASK";
    static final String NOTIFIED = "NOTIFIED";
    static final String AI_INSIGHT = "AI_INSIGHT";

    private static final TypeReference<Map<String, String>> MAP = new TypeReference<>() {};

    private final LeadRepository leads;
    private final TaskRepository tasks;
    private final VoiceLeadActionRepository actions;
    private final TenantNotifier notifier;
    private final com.fms.hr_crm.tenant.voice.compliance.ComplianceService compliance;
    private final com.fms.hr_crm.tenant.voice.campaign.CampaignProgress campaignProgress;
    private final com.fms.hr_crm.tenant.ai.LeadInsightService insights;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final io.micrometer.core.instrument.MeterRegistry meters;

    @Transactional(propagation = Propagation.MANDATORY)
    public void process(VoiceCall call) {
        if (!call.getStatus().isTerminal()) {
            return;
        }
        campaignProgress.onCallFinished(call);
        var lead = leads.findByIdAndTenantId(call.getLeadId(), call.getTenantId()).orElse(null);
        if (lead == null) {
            log.debug("Call {} has no lead any more; nothing to update", call.getId());
            return;
        }
        var outcome = CallOutcome.of(call.getOutcome(), analysis(call));

        once(call, COUNTED, () -> {
            lead.setAiCallCount(lead.getAiCallCount() + 1);
            lead.setAiLastCallAt(call.getEndedAt() != null ? call.getEndedAt() : clock.instant());
            meters.counter(com.fms.hr_crm.common.observability.MetricNames.VOICE_CALLS, "status", call.getStatus().name(),
                    "outcome", outcome.classification() == null ? "UNKNOWN" : outcome.classification()).increment();
            return null;
        });
        if (outcome.interest() && !outcome.classification().equals(lead.getInterestLevel())) {
            lead.setInterestLevel(outcome.classification());
        }
        if (call.getStatus() == VoiceCallStatus.COMPLETED && lead.getStatus() == LeadStatus.NEW) {
            lead.setStatus(LeadStatus.CONTACTED); // only ever forward, never past what an agent set
        }
        if (outcome.optedOut() || "INVALID_NUMBER".equals(outcome.classification())
                || call.getStatus() == VoiceCallStatus.INVALID_NUMBER) {
            once(call, DO_NOT_CALL, () -> {
                lead.setDoNotCall(true);
                compliance.suppress(call.getTenantId(), call.getPhoneE164(), outcome.optedOut()
                                ? com.fms.hr_crm.tenant.voice.compliance.SuppressionReason.OPT_OUT
                                : com.fms.hr_crm.tenant.voice.compliance.SuppressionReason.INVALID_NUMBER,
                        call.getId(), null, "Learned on an AI call");
                log.info("Lead {} marked do-not-call after call {}", lead.getId(), call.getId());
                return null;
            });
        }
        if ("CALLBACK_REQUESTED".equals(outcome.classification()) || "HOT".equals(outcome.classification())
                || outcome.appointmentRequested()) {
            once(call, FOLLOW_UP_TASK, () -> followUp(call, lead, outcome));
        }
        if (call.getStatus() == VoiceCallStatus.COMPLETED && outcome.known()) {
            once(call, AI_INSIGHT, () -> {
                insights.queueAfterCall(lead);
                return null;
            });
        }
        leads.save(lead);
        if (outcome.known() || call.getStatus() != VoiceCallStatus.COMPLETED) {
            once(call, NOTIFIED, () -> {
                notify(call, lead, outcome);
                return null;
            });
        }
    }

    private UUID followUp(VoiceCall call, Lead lead, CallOutcome outcome) {
        var today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        boolean callback = "CALLBACK_REQUESTED".equals(outcome.classification());
        var title = (callback ? "Call back " : "Book a site visit with ") + name(lead);
        var description = new StringBuilder("From an AI call.");
        if (outcome.callbackFor() != null) description.append(" Asked for: ").append(outcome.callbackFor()).append('.');
        if (outcome.reasoning() != null) description.append(' ').append(outcome.reasoning());
        var task = tasks.save(Task.builder()
                .tenantId(call.getTenantId())
                .title(title.length() > 250 ? title.substring(0, 250) : title)
                .description(description.toString())
                .status(TaskStatus.TODO)
                .assignedToId(owner(call, lead))
                .dueDate(callback ? today.plusDays(1) : today)
                .entityType("LEAD")
                .entityId(lead.getId())
                .build());
        log.info("Follow-up task {} created for lead {} after call {}", task.getId(), lead.getId(), call.getId());
        return task.getId();
    }

    private void notify(VoiceCall call, Lead lead, CallOutcome outcome) {
        var title = "AI call with " + name(lead) + ": " + (outcome.known() ? outcome.label() : words(call.getStatus()));
        var body = call.getSummary() != null ? call.getSummary() : outcome.reasoning();
        notifier.notify(call.getTenantId(), owner(call, lead), "AI_CALL_RESULT", title, body, "/tenant/voice/calls/" + call.getId());
    }

    private void once(VoiceCall call, String type, java.util.function.Supplier<UUID> work) {
        if (actions.existsByCallIdAndActionType(call.getId(), type)) {
            return;
        }
        var target = work.get();
        actions.save(VoiceLeadAction.builder().tenantId(call.getTenantId()).callId(call.getId()).actionType(type)
                .targetId(target).createdAt(clock.instant()).build());
    }

    private Map<String, String> analysis(VoiceCall call) {
        if (call.getAnalysisJson() == null || call.getAnalysisJson().isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(call.getAnalysisJson(), MAP);
        } catch (Exception e) {
            log.warn("Analysis of call {} is not readable: {}", call.getId(), e.getMessage());
            return Map.of();
        }
    }

    private static UUID owner(VoiceCall call, Lead lead) {
        return lead.getAssignedAgentId() != null ? lead.getAssignedAgentId() : call.getInitiatedByUserId();
    }

    private static String name(Lead lead) {
        return lead.getLastName() == null || lead.getLastName().isBlank() ? lead.getFirstName()
                : lead.getFirstName() + " " + lead.getLastName();
    }

    private static String words(Enum<?> value) {
        return value.name().toLowerCase().replace('_', ' ');
    }
}

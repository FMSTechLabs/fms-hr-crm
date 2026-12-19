package com.fms.hr_crm.tenant.ai;

import com.fms.hr_crm.common.api.ai.AiUnavailableException;
import com.fms.hr_crm.common.api.ai.LeadInsightApi;
import com.fms.hr_crm.tenant.billing.PlanGuard;
import com.fms.hr_crm.tenant.billing.PlanLimitException;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.response.LeadResponse;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.compliance.ComplianceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

/**
 * The AI's score and next-step suggestion for a lead. Asking only marks the lead QUEUED; the Claude call runs in the
 * background ({@link LeadInsightWorker}) after the transaction commits, never on the request thread. Off unless AI is
 * switched on for the server and the agency's plan includes AI.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LeadInsightService {

    public static final String QUEUED = "QUEUED";
    public static final String DONE = "DONE";
    public static final String FAILED = "FAILED";
    /** A request that has waited this long is taken to be lost (e.g. a restart) and may be asked again. */
    static final Duration STALE = Duration.ofMinutes(5);
    static final Duration COOLDOWN = Duration.ofMinutes(2);

    private final LeadRepository leads;
    private final LeadFactsBuilder factsBuilder;
    private final LeadInsightApi ai;
    private final LeadInsightWorker worker;
    private final PlanGuard planGuard;
    private final RecordAccess recordAccess;
    private final ComplianceService compliance;
    private final TransactionTemplate transactions;
    private final Clock clock;
    @Value("${app.ai.lead-scoring.after-calls:true}")
    private boolean afterCalls;

    public boolean available() {
        return ai.enabled();
    }

    /** Queues a fresh score for a lead the person can see. */
    @Transactional
    public LeadResponse request(TenantUser user, UUID leadId) {
        var lead = leads.findByIdAndTenantId(leadId, user.getTenantId())
                .filter(l -> recordAccess.canSee(user, l.getAssignedAgentId()))
                .orElseThrow(() -> new ResourceNotFoundException("Lead", leadId));
        if (!ai.enabled()) {
            throw new IllegalStateException("AI insights are not switched on");
        }
        planGuard.requireFeature(user.getTenantId(), PlanGuard.AI_CALLING, "AI insights");
        var now = clock.instant();
        if (QUEUED.equals(lead.getAiInsightStatus()) && lead.getAiInsightRequestedAt() != null
                && lead.getAiInsightRequestedAt().plus(STALE).isAfter(now)) {
            throw new IllegalStateException("The AI is already looking at this lead");
        }
        if (DONE.equals(lead.getAiInsightStatus()) && lead.getAiScoredAt() != null && lead.getAiScoredAt().plus(COOLDOWN).isAfter(now)) {
            throw new IllegalStateException("This lead was scored a moment ago");
        }
        queue(lead);
        log.info("AI insight for lead {} asked by {} in tenant {}", leadId, user.getUserId(), user.getTenantId());
        return LeadResponse.from(leads.save(lead));
    }

    /**
     * After an answered AI call: queue a fresh score if AI is on, the plan allows it and nothing is pending. Never
     * fails the call's own transaction. The caller saves the lead.
     */
    public void queueAfterCall(Lead lead) {
        if (!afterCalls || !ai.enabled() || QUEUED.equals(lead.getAiInsightStatus())) {
            return;
        }
        try {
            planGuard.requireFeature(lead.getTenantId(), PlanGuard.AI_CALLING, "AI insights");
        } catch (PlanLimitException e) {
            return;
        }
        queue(lead);
        log.debug("AI insight for lead {} queued after a call", lead.getId());
    }

    /** Runs a queued request: builds the facts, asks the AI (outside any transaction) and stores the answer. */
    public void run(UUID tenantId, UUID leadId) {
        var facts = transactions.execute(status -> leads.findByIdAndTenantId(leadId, tenantId)
                .filter(l -> QUEUED.equals(l.getAiInsightStatus()))
                .map(factsBuilder::build)
                .orElse(null));
        if (facts == null) {
            return;
        }
        com.fms.hr_crm.common.api.ai.LeadInsight insight;
        try {
            insight = ai.score(facts);
        } catch (AiUnavailableException e) {
            log.warn("AI insight for lead {} in tenant {} failed: {}", leadId, tenantId, e.getMessage());
            transactions.executeWithoutResult(status -> leads.findByIdAndTenantId(leadId, tenantId).ifPresent(l -> {
                l.setAiInsightStatus(FAILED);
                leads.save(l);
            }));
            return;
        }
        var today = LocalDate.now(clock.withZone(compliance.zone(tenantId)));
        transactions.executeWithoutResult(status -> leads.findByIdAndTenantId(leadId, tenantId).ifPresent(l -> {
            l.setAiInsightStatus(DONE);
            l.setAiScore(insight.score());
            l.setAiScoreLabel(insight.label());
            l.setAiScoreReason(insight.reason());
            l.setAiNextAction(insight.nextAction());
            l.setAiFollowUpOn(today.plusDays(insight.followUpInDays()));
            l.setAiScoredAt(clock.instant());
            leads.save(l);
        }));
        log.info("Lead {} in tenant {} scored {} ({})", leadId, tenantId, insight.score(), insight.label());
    }

    private void queue(Lead lead) {
        lead.setAiInsightStatus(QUEUED);
        lead.setAiInsightRequestedAt(clock.instant());
        var tenantId = lead.getTenantId();
        var leadId = lead.getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    worker.submit(tenantId, leadId);
                }
            });
        } else {
            worker.submit(tenantId, leadId);
        }
    }
}

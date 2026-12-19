package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.tenant.billing.PlanGuard;
import com.fms.hr_crm.tenant.billing.PlanLimitException;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.voice.compliance.ComplianceService;
import com.fms.hr_crm.tenant.voice.exception.VoiceCallConflictException;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.service.calls.VoiceCallService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * One step of a running campaign: catches up on calls that ended, then fills free call slots with due leads, but
 * only inside the agency's calling hours and while the plan allows more AI calls. A provider that is not ready or a
 * used-up plan pauses the campaign with the reason, instead of failing call after call.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CampaignRunner {

    static final Duration BUSY_RETRY = Duration.ofMinutes(5);

    private final VoiceCampaignRepository campaigns;
    private final VoiceCampaignLeadRepository campaignLeads;
    private final CampaignProgress progress;
    private final LeadRepository leads;
    private final VoiceCallRepository calls;
    private final VoiceCallService callService;
    private final ComplianceService compliance;
    private final PlanGuard planGuard;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<UUID> runningCampaignIds(UUID tenantId) {
        return campaigns.findAllByTenantIdAndStatus(tenantId, CampaignStatus.RUNNING).stream().map(VoiceCampaign::getId).toList();
    }

    /** Returns how many calls were queued. */
    @Transactional
    public int run(UUID tenantId, UUID campaignId) {
        var campaign = campaigns.findByIdAndTenantId(campaignId, tenantId).orElse(null);
        if (campaign == null || campaign.getStatus() != CampaignStatus.RUNNING) {
            return 0;
        }
        var now = clock.instant();
        if (campaign.getScheduledStartAt() != null && now.isBefore(campaign.getScheduledStartAt())) {
            return 0;
        }
        for (var entry : campaignLeads.findAllByCampaignIdAndStatus(campaignId, CampaignLeadStatus.CALLING)) {
            if (entry.getLastCallId() == null) continue;
            calls.findById(entry.getLastCallId()).filter(c -> c.getStatus().isTerminal()).ifPresent(progress::onCallFinished);
        }
        if (progress.completeIfDone(campaign)) {
            return 0;
        }
        if (!compliance.window(tenantId).allows(now)) {
            return 0;
        }
        try {
            planGuard.assertCanStartAiCall(tenantId);
        } catch (PlanLimitException e) {
            pause(campaign, e.getMessage());
            return 0;
        }
        long calling = campaignLeads.countByCampaignIdAndStatus(campaignId, CampaignLeadStatus.CALLING);
        int free = (int) Math.max(0, campaign.getMaxConcurrentCalls() - calling);
        if (free == 0) {
            return 0;
        }
        int queued = 0;
        for (var entry : campaignLeads.findDue(campaignId, CampaignLeadStatus.PENDING, now, PageRequest.of(0, free))) {
            var lead = leads.findByIdAndTenantId(entry.getLeadId(), tenantId).orElse(null);
            String skip = null;
            if (lead == null) skip = "The lead was deleted";
            else if (lead.isDoNotCall()) skip = "Marked do not call";
            else {
                var blocked = compliance.blockReason(tenantId, entry.getPhoneE164(), now);
                if (blocked.isPresent() && blocked.get().contains("do-not-call")) skip = "On the do-not-call list";
            }
            if (skip != null) {
                entry.setStatus(CampaignLeadStatus.SKIPPED);
                entry.setSkipReason(skip);
                campaignLeads.save(entry);
                continue;
            }
            try {
                var call = callService.queueCampaignCall(tenantId, campaignId, lead, entry.getPhoneE164(),
                        campaign.getProviderConfigId(), campaign.getCreatedBy(),
                        "campaign:" + entry.getId() + ":" + (entry.getAttempts() + 1));
                entry.setStatus(CampaignLeadStatus.CALLING);
                entry.setAttempts(entry.getAttempts() + 1);
                entry.setLastCallId(call.getId());
                entry.setNextAttemptAt(null);
                campaignLeads.save(entry);
                queued++;
            } catch (VoiceCallConflictException e) {
                if (e.getMessage() != null && e.getMessage().contains("already in progress")) {
                    entry.setNextAttemptAt(now.plus(BUSY_RETRY));
                    campaignLeads.save(entry);
                } else {
                    pause(campaign, e.getMessage());
                    break;
                }
            }
        }
        progress.completeIfDone(campaign);
        if (queued > 0) {
            log.info("Campaign {} queued {} calls", campaignId, queued);
        }
        return queued;
    }

    private void pause(VoiceCampaign campaign, String reason) {
        campaign.setStatus(CampaignStatus.PAUSED);
        campaign.setPausedReason(reason == null ? "Paused" : reason.length() > 500 ? reason.substring(0, 500) : reason);
        campaigns.save(campaign);
        log.info("Campaign {} paused: {}", campaign.getId(), campaign.getPausedReason());
    }
}

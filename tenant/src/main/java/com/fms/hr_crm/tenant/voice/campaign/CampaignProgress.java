package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

/**
 * Moves a campaign lead on when its call ends: answered → DONE, invalid number → SKIPPED, otherwise a retry later
 * or EXHAUSTED after the last attempt. Completes the campaign when nothing is left to call. Only the lead's latest
 * call counts, so a late or repeated event for an older call changes nothing.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CampaignProgress {

    private final VoiceCampaignRepository campaigns;
    private final VoiceCampaignLeadRepository campaignLeads;
    private final Clock clock;

    @Transactional
    public void onCallFinished(VoiceCall call) {
        if (call.getCampaignId() == null || !call.getStatus().isTerminal()) {
            return;
        }
        var entry = campaignLeads.findByCampaignIdAndLeadId(call.getCampaignId(), call.getLeadId()).orElse(null);
        if (entry == null || !call.getId().equals(entry.getLastCallId())) {
            return;
        }
        if (entry.getStatus() != CampaignLeadStatus.CALLING) {
            // the analysis can arrive after the call ended: keep the outcome current
            if (call.getOutcome() != null && !call.getOutcome().equals(entry.getLastOutcome())) {
                entry.setLastOutcome(call.getOutcome());
                campaignLeads.save(entry);
            }
            return;
        }
        var campaign = campaigns.findByIdAndTenantId(call.getCampaignId(), call.getTenantId()).orElse(null);
        if (campaign == null) {
            return;
        }
        entry.setLastOutcome(call.getOutcome() != null ? call.getOutcome() : call.getStatus().name());
        if (call.getStatus() == VoiceCallStatus.COMPLETED) {
            entry.setStatus(CampaignLeadStatus.DONE);
        } else if (call.getStatus() == VoiceCallStatus.INVALID_NUMBER) {
            entry.setStatus(CampaignLeadStatus.SKIPPED);
            entry.setSkipReason("Invalid number");
        } else if (entry.getAttempts() >= campaign.getMaxAttempts()) {
            entry.setStatus(CampaignLeadStatus.EXHAUSTED);
        } else {
            entry.setStatus(CampaignLeadStatus.PENDING);
            entry.setNextAttemptAt(clock.instant().plus(Duration.ofMinutes(campaign.getRetryAfterMinutes())));
        }
        campaignLeads.save(entry);
        log.debug("Campaign {} lead {} is now {}", campaign.getId(), entry.getLeadId(), entry.getStatus());
        completeIfDone(campaign);
    }

    /** Marks a running campaign completed when no lead is waiting or being called. Returns whether it did. */
    @Transactional
    public boolean completeIfDone(VoiceCampaign campaign) {
        if (campaign.getStatus() != CampaignStatus.RUNNING) {
            return false;
        }
        long open = campaignLeads.countByCampaignIdAndStatusIn(campaign.getId(),
                List.of(CampaignLeadStatus.PENDING, CampaignLeadStatus.CALLING));
        if (open > 0) {
            return false;
        }
        campaign.setStatus(CampaignStatus.COMPLETED);
        campaign.setFinishedAt(clock.instant());
        campaigns.save(campaign);
        log.info("Campaign {} completed", campaign.getId());
        return true;
    }
}

package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CampaignProgressTest {

    private final VoiceCampaignRepository campaigns = mock(VoiceCampaignRepository.class);
    private final VoiceCampaignLeadRepository leads = mock(VoiceCampaignLeadRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T10:00:00Z"), ZoneOffset.UTC);
    private final CampaignProgress progress = new CampaignProgress(campaigns, leads, clock);
    private final UUID tenant = UUID.randomUUID();
    private VoiceCampaign campaign;
    private VoiceCampaignLead entry;
    private final UUID callId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        campaign = VoiceCampaign.builder().id(UUID.randomUUID()).tenantId(tenant).status(CampaignStatus.RUNNING)
                .maxAttempts(2).retryAfterMinutes(60).build();
        entry = VoiceCampaignLead.builder().campaignId(campaign.getId()).leadId(UUID.randomUUID())
                .status(CampaignLeadStatus.CALLING).attempts(1).lastCallId(callId).build();
        when(campaigns.findByIdAndTenantId(campaign.getId(), tenant)).thenReturn(Optional.of(campaign));
        when(leads.findByCampaignIdAndLeadId(campaign.getId(), entry.getLeadId())).thenReturn(Optional.of(entry));
        when(leads.countByCampaignIdAndStatusIn(eq(campaign.getId()), anyList())).thenReturn(3L);
    }

    private VoiceCall call(VoiceCallStatus status, String outcome) {
        return VoiceCall.builder().id(callId).tenantId(tenant).campaignId(campaign.getId()).leadId(entry.getLeadId())
                .status(status).outcome(outcome).build();
    }

    @Test
    void unansweredCallsAreRetriedThenExhausted() {
        progress.onCallFinished(call(VoiceCallStatus.NO_ANSWER, null));
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.PENDING);
        assertThat(entry.getNextAttemptAt()).isEqualTo(Instant.parse("2026-12-19T11:00:00Z"));
        assertThat(entry.getLastOutcome()).isEqualTo("NO_ANSWER");

        entry.setStatus(CampaignLeadStatus.CALLING);
        entry.setAttempts(2);
        progress.onCallFinished(call(VoiceCallStatus.BUSY, null));
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.EXHAUSTED);
    }

    @Test
    void answeredAndInvalidCallsEndTheLeadAndTheLastOneCompletesTheCampaign() {
        when(leads.countByCampaignIdAndStatusIn(eq(campaign.getId()), anyList())).thenReturn(0L);
        progress.onCallFinished(call(VoiceCallStatus.COMPLETED, "WARM"));
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.DONE);
        assertThat(entry.getLastOutcome()).isEqualTo("WARM");
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.COMPLETED);
        assertThat(campaign.getFinishedAt()).isEqualTo(clock.instant());

        entry.setStatus(CampaignLeadStatus.CALLING);
        progress.onCallFinished(call(VoiceCallStatus.INVALID_NUMBER, null));
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.SKIPPED);
        progress.onCallFinished(call(VoiceCallStatus.INVALID_NUMBER, "INVALID_NUMBER"));
        assertThat(entry.getLastOutcome()).isEqualTo("INVALID_NUMBER");
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.SKIPPED);
    }

    @Test
    void eventsForOtherCallsOrUnfinishedCallsChangeNothing() {
        var older = call(VoiceCallStatus.COMPLETED, null);
        entry.setLastCallId(UUID.randomUUID());
        progress.onCallFinished(older);
        progress.onCallFinished(VoiceCall.builder().id(callId).status(VoiceCallStatus.COMPLETED).build()); // no campaign
        entry.setLastCallId(callId);
        progress.onCallFinished(call(VoiceCallStatus.IN_PROGRESS, null));
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.CALLING);
        verify(leads, never()).save(any());
        campaign.setStatus(CampaignStatus.PAUSED);
        assertThat(progress.completeIfDone(campaign)).isFalse();
    }
}

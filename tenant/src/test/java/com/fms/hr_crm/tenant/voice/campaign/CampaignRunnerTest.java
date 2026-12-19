package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.tenant.billing.PlanGuard;
import com.fms.hr_crm.tenant.billing.PlanLimitException;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.voice.compliance.CallingWindow;
import com.fms.hr_crm.tenant.voice.compliance.ComplianceService;
import com.fms.hr_crm.tenant.voice.exception.VoiceCallConflictException;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.service.calls.VoiceCallService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CampaignRunnerTest {

    private final VoiceCampaignRepository campaigns = mock(VoiceCampaignRepository.class);
    private final VoiceCampaignLeadRepository campaignLeads = mock(VoiceCampaignLeadRepository.class);
    private final CampaignProgress progress = mock(CampaignProgress.class);
    private final LeadRepository leads = mock(LeadRepository.class);
    private final VoiceCallRepository calls = mock(VoiceCallRepository.class);
    private final VoiceCallService callService = mock(VoiceCallService.class);
    private final ComplianceService compliance = mock(ComplianceService.class);
    private final PlanGuard planGuard = mock(PlanGuard.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T10:00:00Z"), ZoneOffset.UTC);
    private final CampaignRunner runner = new CampaignRunner(campaigns, campaignLeads, progress, leads, calls, callService,
            compliance, planGuard, clock);
    private final UUID tenant = UUID.randomUUID();
    private VoiceCampaign campaign;
    private Lead lead;
    private VoiceCampaignLead entry;

    @BeforeEach
    void setUp() {
        campaign = VoiceCampaign.builder().id(UUID.randomUUID()).tenantId(tenant).status(CampaignStatus.RUNNING)
                .maxConcurrentCalls(2).createdBy(UUID.randomUUID()).build();
        lead = Lead.builder().id(UUID.randomUUID()).tenantId(tenant).firstName("L").build();
        entry = VoiceCampaignLead.builder().id(UUID.randomUUID()).campaignId(campaign.getId()).leadId(lead.getId())
                .phoneE164("+919876543210").status(CampaignLeadStatus.PENDING).build();
        when(campaigns.findByIdAndTenantId(campaign.getId(), tenant)).thenReturn(Optional.of(campaign));
        when(leads.findByIdAndTenantId(lead.getId(), tenant)).thenReturn(Optional.of(lead));
        when(compliance.window(tenant)).thenReturn(new CallingWindow(LocalTime.MIDNIGHT, LocalTime.MIDNIGHT, null, ZoneOffset.UTC));
        when(compliance.blockReason(any(), any(), any())).thenReturn(Optional.empty());
        when(campaignLeads.findDue(eq(campaign.getId()), eq(CampaignLeadStatus.PENDING), any(), any())).thenReturn(List.of(entry));
    }

    @Test
    void dueLeadsAreCalledUpToTheFreeSlots() {
        var call = VoiceCall.builder().id(UUID.randomUUID()).build();
        when(callService.queueCampaignCall(eq(tenant), eq(campaign.getId()), eq(lead), eq("+919876543210"), any(),
                eq(campaign.getCreatedBy()), eq("campaign:" + entry.getId() + ":1"))).thenReturn(call);

        assertThat(runner.run(tenant, campaign.getId())).isEqualTo(1);
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.CALLING);
        assertThat(entry.getAttempts()).isEqualTo(1);
        assertThat(entry.getLastCallId()).isEqualTo(call.getId());

        when(campaignLeads.countByCampaignIdAndStatus(campaign.getId(), CampaignLeadStatus.CALLING)).thenReturn(2L);
        assertThat(runner.run(tenant, campaign.getId())).isZero();
    }

    @Test
    void finishedCallsAreCaughtUpAndBlockedLeadsSkipped() {
        var callingEntry = VoiceCampaignLead.builder().lastCallId(UUID.randomUUID()).status(CampaignLeadStatus.CALLING).build();
        var ended = VoiceCall.builder().id(callingEntry.getLastCallId()).status(VoiceCallStatus.COMPLETED).build();
        when(campaignLeads.findAllByCampaignIdAndStatus(campaign.getId(), CampaignLeadStatus.CALLING)).thenReturn(List.of(callingEntry));
        when(calls.findById(ended.getId())).thenReturn(Optional.of(ended));
        lead.setDoNotCall(true);

        runner.run(tenant, campaign.getId());

        verify(progress).onCallFinished(ended);
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.SKIPPED);
        verifyNoInteractions(callService);
    }

    @Test
    void outsideHoursOrBeforeTheStartNothingHappens() {
        when(compliance.window(tenant)).thenReturn(new CallingWindow(LocalTime.of(18, 0), LocalTime.of(19, 0), null, ZoneOffset.UTC));
        assertThat(runner.run(tenant, campaign.getId())).isZero();
        campaign.setScheduledStartAt(clock.instant().plusSeconds(60));
        assertThat(runner.run(tenant, campaign.getId())).isZero();
        campaign.setStatus(CampaignStatus.PAUSED);
        assertThat(runner.run(tenant, campaign.getId())).isZero();
        verifyNoInteractions(callService);
    }

    @Test
    void aUsedUpPlanOrAnUnreadyProviderPausesTheCampaign() {
        doThrow(new PlanLimitException("Your plan allows 10 AI calls this month")).when(planGuard).assertCanStartAiCall(tenant);
        runner.run(tenant, campaign.getId());
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        assertThat(campaign.getPausedReason()).contains("10 AI calls");

        doNothing().when(planGuard).assertCanStartAiCall(tenant);
        campaign.setStatus(CampaignStatus.RUNNING);
        when(callService.queueCampaignCall(any(), any(), any(), anyString(), any(), any(), anyString()))
                .thenThrow(new VoiceCallConflictException("Provider 'Bolna' is not ready: no key"));
        runner.run(tenant, campaign.getId());
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        assertThat(campaign.getPausedReason()).contains("not ready");
    }

    @Test
    void aLeadAlreadyOnACallIsTriedAgainLater() {
        when(callService.queueCampaignCall(any(), any(), any(), anyString(), any(), any(), anyString()))
                .thenThrow(new VoiceCallConflictException("An AI call to this lead is already in progress"));
        runner.run(tenant, campaign.getId());
        assertThat(entry.getStatus()).isEqualTo(CampaignLeadStatus.PENDING);
        assertThat(entry.getNextAttemptAt()).isEqualTo(clock.instant().plus(CampaignRunner.BUSY_RETRY));
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.RUNNING);
        when(campaigns.findAllByTenantIdAndStatus(tenant, CampaignStatus.RUNNING)).thenReturn(List.of(campaign));
        assertThat(runner.runningCampaignIds(tenant)).containsExactly(campaign.getId());
    }
}

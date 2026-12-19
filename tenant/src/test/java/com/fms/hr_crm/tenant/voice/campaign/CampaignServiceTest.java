package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.billing.PlanGuard;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.compliance.SuppressedNumberRepository;
import com.fms.hr_crm.tenant.voice.exception.VoiceCallConflictException;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.service.calls.PhoneNumberNormalizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CampaignServiceTest {

    private final VoiceCampaignRepository campaigns = mock(VoiceCampaignRepository.class);
    private final VoiceCampaignLeadRepository campaignLeads = mock(VoiceCampaignLeadRepository.class);
    private final LeadRepository leads = mock(LeadRepository.class);
    private final SuppressedNumberRepository suppressed = mock(SuppressedNumberRepository.class);
    private final VoiceProviderConfigRepository providers = mock(VoiceProviderConfigRepository.class);
    private final PlanGuard planGuard = mock(PlanGuard.class);
    private final TenantAuditRecorder audit = mock(TenantAuditRecorder.class);
    private final CampaignService service = new CampaignService(campaigns, campaignLeads, leads, suppressed, providers,
            new PhoneNumberNormalizer(), new RecordAccess(mock(TenantUserRepository.class)), planGuard, audit,
            Clock.fixed(Instant.parse("2026-12-19T10:00:00Z"), ZoneOffset.UTC));
    private final UUID tenant = UUID.randomUUID();
    private final TenantUser admin = new TenantUser(UUID.randomUUID(), "a@x.local", "TENANT_ADMIN", tenant, "TENANT",
            new TenantAccess(EnumSet.of(Permission.AI_SETTINGS_MANAGE), DataScope.ALL, null, null));
    private Lead good, noPhone, optedOut, listed, contacted;

    private Lead lead(String phone, LeadStatus status) {
        return Lead.builder().id(UUID.randomUUID()).tenantId(tenant).firstName("L").phone(phone).status(status).source("Website").build();
    }

    @BeforeEach
    void setUp() {
        good = lead("98765 43210", LeadStatus.NEW);
        noPhone = lead(null, LeadStatus.NEW);
        optedOut = lead("98765 43211", LeadStatus.NEW);
        optedOut.setDoNotCall(true);
        listed = lead("98765 43212", LeadStatus.NEW);
        contacted = lead("98765 43213", LeadStatus.CONTACTED);
        when(leads.findAllByTenantId(tenant)).thenReturn(List.of(good, noPhone, optedOut, listed, contacted));
        when(suppressed.existsByTenantIdAndPhoneE164(tenant, "+919876543212")).thenReturn(true);
        when(campaigns.save(any())).thenAnswer(i -> {
            VoiceCampaign c = i.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            return c;
        });
    }

    @Test
    void previewShowsWhoWillBeCalledAndWhyOthersAreSkipped() {
        var preview = service.preview(admin, new CampaignFilter(null, List.of(LeadStatus.NEW), "website", null, null, null));
        assertThat(preview.matched()).isEqualTo(4);
        assertThat(preview.callable()).isEqualTo(1);
        assertThat(preview.skipped()).extracting(CampaignViews.Skipped::reason)
                .containsExactlyInAnyOrder("No valid phone number", "Marked do not call", "On the do-not-call list");
    }

    @SuppressWarnings("unchecked")
    @Test
    void createSnapshotsTheLeadsAsADraft() {
        var created = service.create(admin, new CampaignViews.CreateRequest(" Diwali offers ", null, null, null, null, null, null,
                new CampaignFilter(List.of(good.getId(), noPhone.getId()), null, null, null, null, null)));
        assertThat(created.name()).isEqualTo("Diwali offers");
        assertThat(created.status()).isEqualTo(CampaignStatus.DRAFT);
        assertThat(created.maxConcurrentCalls()).isEqualTo(2);
        var saved = ArgumentCaptor.forClass(List.class);
        verify(campaignLeads).saveAll(saved.capture());
        List<VoiceCampaignLead> rows = saved.getValue();
        assertThat(rows).extracting(VoiceCampaignLead::getStatus)
                .containsExactlyInAnyOrder(CampaignLeadStatus.PENDING, CampaignLeadStatus.SKIPPED);
        assertThat(rows).filteredOn(r -> r.getStatus() == CampaignLeadStatus.PENDING).first()
                .extracting(VoiceCampaignLead::getPhoneE164).isEqualTo("+919876543210");
        verify(audit).record(eq(tenant), eq("CAMPAIGN_CREATED"), anyString());
    }

    @Test
    void badSettingsAreRefused() {
        var all = new CampaignFilter(null, null, null, null, null, null);
        assertThatThrownBy(() -> service.create(admin, new CampaignViews.CreateRequest(" ", null, null, null, null, null, null, all)))
                .hasMessageContaining("name");
        assertThatThrownBy(() -> service.create(admin, new CampaignViews.CreateRequest("x", null, null, 11, null, null, null, all)))
                .hasMessageContaining("between 1 and 10");
        assertThatThrownBy(() -> service.create(admin, new CampaignViews.CreateRequest("x", null, null, null, null, 5, null, all)))
                .hasMessageContaining("between 15 and 1440");
        assertThatThrownBy(() -> service.create(admin, new CampaignViews.CreateRequest("x", null, null, null, null, null, null,
                new CampaignFilter(null, List.of(LeadStatus.CLOSED_WON), null, null, null, null)))).hasMessageContaining("No leads");
        var unknown = UUID.randomUUID();
        assertThatThrownBy(() -> service.create(admin, new CampaignViews.CreateRequest("x", null, unknown, null, null, null, null, all)))
                .isInstanceOf(VoiceResourceNotFoundException.class);
    }

    @Test
    void startPauseResumeAndStopFollowTheLifecycle() {
        var campaign = VoiceCampaign.builder().id(UUID.randomUUID()).tenantId(tenant).name("C").status(CampaignStatus.DRAFT).build();
        when(campaigns.findByIdAndTenantId(campaign.getId(), tenant)).thenReturn(Optional.of(campaign));
        when(campaignLeads.countByCampaignIdAndStatusIn(eq(campaign.getId()), anyList())).thenReturn(0L);
        assertThatThrownBy(() -> service.start(admin, campaign.getId())).hasMessageContaining("left to call");

        when(campaignLeads.countByCampaignIdAndStatusIn(eq(campaign.getId()), anyList())).thenReturn(3L);
        assertThat(service.start(admin, campaign.getId()).status()).isEqualTo(CampaignStatus.RUNNING);
        verify(planGuard, atLeastOnce()).requireFeature(tenant, PlanGuard.AI_CALLING, "AI calling");
        assertThat(campaign.getStartedAt()).isNotNull();
        assertThatThrownBy(() -> service.start(admin, campaign.getId())).isInstanceOf(VoiceCallConflictException.class);
        assertThat(service.pause(admin, campaign.getId()).pausedReason()).contains("Paused");
        assertThatThrownBy(() -> service.pause(admin, campaign.getId())).isInstanceOf(VoiceCallConflictException.class);
        assertThat(service.start(admin, campaign.getId()).pausedReason()).isNull();
        assertThat(service.stop(admin, campaign.getId()).status()).isEqualTo(CampaignStatus.STOPPED);
        assertThatThrownBy(() -> service.stop(admin, campaign.getId())).hasMessageContaining("already ended");
        verify(audit).record(eq(tenant), eq("CAMPAIGN_RESUMED"), anyString());
        assertThatThrownBy(() -> service.get(admin, UUID.randomUUID())).isInstanceOf(VoiceResourceNotFoundException.class);
    }

    @Test
    void listAndLeadsShowMaskedNumbers() {
        var campaign = VoiceCampaign.builder().id(UUID.randomUUID()).tenantId(tenant).name("C").status(CampaignStatus.DRAFT).build();
        when(campaigns.findByIdAndTenantId(campaign.getId(), tenant)).thenReturn(Optional.of(campaign));
        when(campaigns.findAllByTenantIdOrderByCreatedAtDesc(tenant)).thenReturn(List.of(campaign));
        when(campaignLeads.findAllByCampaignIdOrderByCreatedAtAsc(campaign.getId())).thenReturn(List.of(
                VoiceCampaignLead.builder().leadId(good.getId()).phoneE164("+919876543210").status(CampaignLeadStatus.PENDING).build(),
                VoiceCampaignLead.builder().leadId(UUID.randomUUID()).status(CampaignLeadStatus.SKIPPED).build()));
        when(leads.findAllById(any())).thenReturn(List.of(good));
        assertThat(service.list(admin)).hasSize(1);
        var rows = service.leads(admin, campaign.getId());
        assertThat(rows.get(0).phone()).doesNotContain("43210".substring(0, 3) + "43210");
        assertThat(rows.get(1).name()).isEqualTo("Deleted lead");
    }
}

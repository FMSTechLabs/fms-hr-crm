package com.fms.hr_crm.tenant.voice.analytics;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.campaign.VoiceCampaign;
import com.fms.hr_crm.tenant.voice.campaign.VoiceCampaignRepository;
import com.fms.hr_crm.tenant.voice.compliance.ComplianceService;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VoiceAnalyticsServiceTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    private final VoiceCallRepository calls = mock(VoiceCallRepository.class);
    private final VoiceCampaignRepository campaigns = mock(VoiceCampaignRepository.class);
    private final ComplianceService compliance = mock(ComplianceService.class);
    private final VoiceAnalyticsService service = new VoiceAnalyticsService(calls, campaigns,
            new RecordAccess(mock(TenantUserRepository.class)), compliance,
            Clock.fixed(Instant.parse("2026-12-19T20:00:00Z"), ZoneOffset.UTC));   // already 20 Dec in Kolkata
    private final UUID tenant = UUID.randomUUID();
    private final UUID me = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final UUID campaignId = UUID.randomUUID();
    private final List<VoiceCall> list = new ArrayList<>();

    private TenantUser user(DataScope scope) {
        return new TenantUser(me, "me@x.local", "SALES_AGENT", tenant, "TENANT",
                new TenantAccess(EnumSet.of(Permission.AI_CALLS_VIEW), scope, null, null));
    }

    private void call(String queued, VoiceCallStatus status, String outcome, Integer secs, UUID agent, UUID campaign, String cost) {
        list.add(VoiceCall.builder().id(UUID.randomUUID()).tenantId(tenant).queuedAt(Instant.parse(queued)).status(status)
                .outcome(outcome).durationSec(secs).leadAgentId(agent).campaignId(campaign)
                .estimatedCost(cost == null ? null : new BigDecimal(cost)).costCurrency(cost == null ? null : "INR").build());
    }

    @BeforeEach
    void setUp() {
        when(compliance.zone(tenant)).thenReturn(KOLKATA);
        call("2026-12-18T05:00:00Z", VoiceCallStatus.COMPLETED, "HOT", 120, me, campaignId, "4.50");
        call("2026-12-18T06:00:00Z", VoiceCallStatus.COMPLETED, "COLD", 60, other, null, "2.00");
        call("2026-12-19T19:00:00Z", VoiceCallStatus.NO_ANSWER, null, null, me, campaignId, null); // 20 Dec 00:30 in Kolkata
        call("2026-12-19T07:00:00Z", VoiceCallStatus.IN_PROGRESS, null, null, me, null, null);
        call("2026-12-19T08:00:00Z", VoiceCallStatus.COMPLETED, null, 30, me, null, null);
        call("2026-12-19T09:00:00Z", VoiceCallStatus.CANCELLED, null, null, null, null, null); // no lead agent
        when(calls.findAllByTenantIdAndQueuedAtGreaterThanEqualAndQueuedAtLessThan(eq(tenant), any(), any())).thenReturn(list);
        when(campaigns.findAllById(any())).thenReturn(List.of(VoiceCampaign.builder().id(campaignId).tenantId(tenant).name("Expo").build()));
    }

    @Test
    void summaryCountsConnectionsOutcomesDaysAndCampaigns() {
        var a = service.summary(user(DataScope.ALL), LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 20));

        verify(calls).findAllByTenantIdAndQueuedAtGreaterThanEqualAndQueuedAtLessThan(tenant,
                Instant.parse("2026-12-17T18:30:00Z"), Instant.parse("2026-12-20T18:30:00Z"));
        var t = a.totals();
        assertThat(t.calls()).isEqualTo(6);
        assertThat(t.finished()).isEqualTo(5);
        assertThat(t.connected()).isEqualTo(3);
        assertThat(t.connectRate()).isEqualByComparingTo("60.0");
        assertThat(t.avgTalkSeconds()).isEqualTo(70);
        assertThat(t.talkMinutes()).isEqualTo(4);
        assertThat(t.hotOrAppointment()).isEqualTo(1);
        assertThat(t.estimatedCost()).isEqualByComparingTo("6.50");
        assertThat(t.currency()).isEqualTo("INR");
        assertThat(a.byOutcome()).extracting(VoiceAnalytics.Count::key).containsExactlyInAnyOrder("HOT", "COLD", "NOT_CLASSIFIED");
        assertThat(a.daily()).extracting(VoiceAnalytics.Day::calls).containsExactly(2L, 3L, 1L);
        assertThat(a.campaigns()).singleElement().satisfies(c -> {
            assertThat(c.name()).isEqualTo("Expo");
            assertThat(c.calls()).isEqualTo(2);
            assertThat(c.connected()).isEqualTo(1);
        });
        assertThat(a.timezone()).isEqualTo("Asia/Kolkata");
    }

    @Test
    void ownScopeSeesOnlyTheirLeadsCallsAndDefaultsToTheLast30AgencyDays() {
        var a = service.summary(user(DataScope.OWN), null, null);
        assertThat(a.to()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(a.from()).isEqualTo(LocalDate.of(2026, 11, 21));
        assertThat(a.daily()).hasSize(30);
        assertThat(a.totals().calls()).isEqualTo(4);
    }

    @Test
    void badPeriodsAreRefused() {
        assertThatThrownBy(() -> service.summary(user(DataScope.ALL), LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)))
                .hasMessageContaining("after");
        assertThatThrownBy(() -> service.summary(user(DataScope.ALL), LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 1)))
                .hasMessageContaining("at most a year");
    }

    @Test
    void outcomeRowsGroupFinishedCallsByResult() {
        var rows = service.outcomeRows(user(DataScope.ALL), LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 20));
        assertThat(rows.get(0)).containsExactly("Result", "Calls", "Share %", "Avg talk (s)");
        assertThat(rows).extracting(r -> r.get(0)).contains("Hot", "Cold", "No answer", "Cancelled", "Answered not classified", "Total");
        assertThat(rows.get(rows.size() - 1)).containsExactly("Total", 5L, BigDecimal.valueOf(100), "");
        assertThat(rows).filteredOn(r -> r.get(0).equals("Hot")).singleElement()
                .satisfies(r -> assertThat(r).containsExactly("Hot", 1L, new BigDecimal("20.0"), 120L));
    }
}

package com.fms.hr_crm.tenant.ai;

import com.fms.hr_crm.common.api.ai.AiUnavailableException;
import com.fms.hr_crm.common.api.ai.LeadFacts;
import com.fms.hr_crm.common.api.ai.LeadInsight;
import com.fms.hr_crm.common.api.ai.LeadInsightApi;
import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.billing.PlanGuard;
import com.fms.hr_crm.tenant.billing.PlanLimitException;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.compliance.ComplianceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LeadInsightServiceTest {

    private final LeadRepository leads = mock(LeadRepository.class);
    private final LeadFactsBuilder facts = mock(LeadFactsBuilder.class);
    private final LeadInsightApi ai = mock(LeadInsightApi.class);
    private final LeadInsightWorker worker = mock(LeadInsightWorker.class);
    private final PlanGuard planGuard = mock(PlanGuard.class);
    private final ComplianceService compliance = mock(ComplianceService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T20:00:00Z"), ZoneOffset.UTC);
    private LeadInsightService service;
    private final UUID tenant = UUID.randomUUID();
    private final UUID me = UUID.randomUUID();
    private Lead lead;

    @BeforeEach
    void setUp() {
        var txManager = mock(PlatformTransactionManager.class);
        when(txManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new LeadInsightService(leads, facts, ai, worker, planGuard, new RecordAccess(mock(TenantUserRepository.class)),
                compliance, new TransactionTemplate(txManager), clock);
        ReflectionTestUtils.setField(service, "afterCalls", true);
        lead = Lead.builder().id(UUID.randomUUID()).tenantId(tenant).firstName("L").assignedAgentId(me).build();
        when(leads.findByIdAndTenantId(lead.getId(), tenant)).thenReturn(Optional.of(lead));
        when(leads.save(any())).thenAnswer(i -> i.getArgument(0));
        when(ai.enabled()).thenReturn(true);
        when(compliance.zone(tenant)).thenReturn(ZoneId.of("Asia/Kolkata"));
    }

    private TenantUser user(DataScope scope) {
        return new TenantUser(me, "me@x.local", "SALES_AGENT", tenant, "TENANT",
                new TenantAccess(EnumSet.of(Permission.LEADS_UPDATE), scope, null, null));
    }

    @Test
    void askingQueuesTheLeadAndTheWorkerRunsWithoutATransactionSync() {
        var response = service.request(user(DataScope.OWN), lead.getId());
        assertThat(response.aiInsight().status()).isEqualTo("QUEUED");
        assertThat(lead.getAiInsightRequestedAt()).isEqualTo(clock.instant());
        verify(worker).submit(tenant, lead.getId());
        verify(planGuard).requireFeature(tenant, PlanGuard.AI_CALLING, "AI insights");
        assertThatThrownBy(() -> service.request(user(DataScope.OWN), lead.getId())).hasMessageContaining("already looking");
    }

    @Test
    void askingIsRefusedWhenOffHiddenOrJustScored() {
        lead.setAssignedAgentId(UUID.randomUUID());
        assertThatThrownBy(() -> service.request(user(DataScope.OWN), lead.getId())).isInstanceOf(ResourceNotFoundException.class);
        lead.setAssignedAgentId(me);
        when(ai.enabled()).thenReturn(false);
        assertThatThrownBy(() -> service.request(user(DataScope.OWN), lead.getId())).hasMessageContaining("not switched on");
        when(ai.enabled()).thenReturn(true);
        lead.setAiInsightStatus("DONE");
        lead.setAiScoredAt(clock.instant().minusSeconds(30));
        assertThatThrownBy(() -> service.request(user(DataScope.OWN), lead.getId())).hasMessageContaining("a moment ago");
        lead.setAiInsightStatus("QUEUED");
        lead.setAiInsightRequestedAt(clock.instant().minusSeconds(600)); // stale
        assertThat(service.request(user(DataScope.OWN), lead.getId()).aiInsight().status()).isEqualTo("QUEUED");
        assertThat(service.available()).isTrue();
    }

    @Test
    void runStoresTheAnswerWithTheFollowUpDateInTheAgencysTimeZone() {
        lead.setAiInsightStatus("QUEUED");
        var f = new LeadFacts(tenant, "NEW", null, null, 0, 1, null, 0, List.of(), List.of());
        when(facts.build(lead)).thenReturn(f);
        when(ai.score(f)).thenReturn(new LeadInsight(81, "HOT", "Named a budget", "Call today", 1));

        service.run(tenant, lead.getId());

        assertThat(lead.getAiInsightStatus()).isEqualTo("DONE");
        assertThat(lead.getAiScore()).isEqualTo(81);
        assertThat(lead.getAiScoreLabel()).isEqualTo("HOT");
        assertThat(lead.getAiNextAction()).isEqualTo("Call today");
        assertThat(lead.getAiFollowUpOn()).isEqualTo(LocalDate.of(2026, 12, 21)); // already 20 Dec in Kolkata
        assertThat(lead.getAiScoredAt()).isEqualTo(clock.instant());
    }

    @Test
    void aFailedOrUnqueuedRunLeavesTheScoreAlone() {
        lead.setAiInsightStatus("QUEUED");
        lead.setAiScore(40);
        when(facts.build(lead)).thenReturn(mock(LeadFacts.class));
        when(ai.score(any())).thenThrow(new AiUnavailableException("The AI call failed"));
        service.run(tenant, lead.getId());
        assertThat(lead.getAiInsightStatus()).isEqualTo("FAILED");
        assertThat(lead.getAiScore()).isEqualTo(40);

        clearInvocations(ai);
        service.run(tenant, lead.getId());   // no longer QUEUED
        verifyNoInteractions(ai);
    }

    @Test
    void afterACallTheLeadIsQueuedOnlyWhenAllowed() {
        service.queueAfterCall(lead);
        assertThat(lead.getAiInsightStatus()).isEqualTo("QUEUED");
        verify(worker).submit(tenant, lead.getId());

        var other = Lead.builder().id(UUID.randomUUID()).tenantId(tenant).build();
        doThrow(new PlanLimitException("no AI")).when(planGuard).requireFeature(tenant, PlanGuard.AI_CALLING, "AI insights");
        service.queueAfterCall(other);
        assertThat(other.getAiInsightStatus()).isNull();

        ReflectionTestUtils.setField(service, "afterCalls", false);
        doNothing().when(planGuard).requireFeature(any(), any(), any());
        service.queueAfterCall(other);
        assertThat(other.getAiInsightStatus()).isNull();
        verify(worker, times(1)).submit(any(), any());
    }
}

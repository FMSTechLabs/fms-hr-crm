package com.fms.hr_crm.tenant.reports;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.entity.Appointment;
import com.fms.hr_crm.tenant.model.entity.Deal;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.AppointmentStatus;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.DealStatus;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.AppointmentRepository;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.DealRepository;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ReportServiceTest {

    private final LeadRepository leads = mock(LeadRepository.class);
    private final DealRepository deals = mock(DealRepository.class);
    private final ClientRepository clients = mock(ClientRepository.class);
    private final AppointmentRepository appointments = mock(AppointmentRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final VoiceCallRepository calls = mock(VoiceCallRepository.class);
    private final TenantUserRepository users = mock(TenantUserRepository.class);
    private final com.fms.hr_crm.tenant.voice.analytics.VoiceAnalyticsService voiceAnalytics =
            org.mockito.Mockito.mock(com.fms.hr_crm.tenant.voice.analytics.VoiceAnalyticsService.class);
    private final ReportService service = new ReportService(leads, deals, clients, appointments, tasks, calls, users,
            new RecordAccess(users), voiceAnalytics);

    private final UUID tenant = UUID.randomUUID();
    private final UUID ravi = UUID.randomUUID();
    private final UUID meera = UUID.randomUUID();
    private final LocalDate from = LocalDate.of(2026, 12, 1);
    private final LocalDate to = LocalDate.of(2026, 12, 31);
    private final LocalDateTime inside = LocalDateTime.of(2026, 12, 10, 12, 0);
    private final LocalDateTime before = LocalDateTime.of(2026, 11, 20, 12, 0);

    private com.fms.hr_crm.tenant.security.TenantUser viewer(DataScope scope, UUID self) {
        return new com.fms.hr_crm.tenant.security.TenantUser(self, "u@x.local", "SALES_MANAGER", tenant, "TENANT",
                new TenantAccess(EnumSet.of(Permission.REPORTS_VIEW), scope, null, null));
    }

    private void colleagues() {
        var r = TenantUser.builder().authUserId(ravi).firstName("Ravi").lastName("S").status(UserStatus.ACTIVE).build();
        var m = TenantUser.builder().authUserId(meera).firstName("Meera").lastName("K").status(UserStatus.ACTIVE).build();
        when(users.findAllByTenantIdAndStatusNot(tenant, UserStatus.DELETED)).thenReturn(List.of(r, m));
    }

    private Lead lead(LeadStatus status, String source, UUID agent, LocalDateTime created) {
        var l = Lead.builder().tenantId(tenant).firstName("L").status(status).source(source).assignedAgentId(agent).build();
        l.setCreatedAt(created);
        return l;
    }

    @Test
    void pipelineCountsLeadsAddedInThePeriodByStatus() {
        when(leads.findAllByTenantId(tenant)).thenReturn(List.of(
                lead(LeadStatus.NEW, null, ravi, inside), lead(LeadStatus.NEW, null, ravi, inside),
                lead(LeadStatus.CLOSED_WON, null, ravi, inside), lead(LeadStatus.NEW, null, ravi, before)));

        var table = service.run(viewer(DataScope.ALL, null), ReportType.PIPELINE, from, to);

        assertThat(table.columns()).containsExactly("Status", "Leads", "Share %");
        assertThat(table.rows().get(0)).containsExactly("New", 2L, new BigDecimal("66.7"));
        assertThat(table.rows().get(5)).containsExactly("Closed won", 1L, new BigDecimal("33.3"));
        assertThat(table.rows().get(7)).containsExactly("Total", 3L, BigDecimal.valueOf(100));
        assertThat(table.title()).isEqualTo("Lead pipeline");
    }

    @Test
    void sourcesAreSortedBySizeWithConversion() {
        when(leads.findAllByTenantId(tenant)).thenReturn(List.of(
                lead(LeadStatus.CLOSED_WON, "Website", ravi, inside), lead(LeadStatus.NEW, "Website ", ravi, inside),
                lead(LeadStatus.NEW, null, ravi, inside)));
        var rows = service.run(viewer(DataScope.ALL, null), ReportType.LEAD_SOURCES, from, to).rows();
        assertThat(rows).containsExactly(List.of("Website", 2L, 1L, new BigDecimal("50.0")),
                List.of("Unknown", 1L, 0L, BigDecimal.ZERO.setScale(1)));
    }

    @Test
    void dealsPerAgentWithWonValueAndCommissionAndOnlyVisibleAgents() {
        colleagues();
        var won = Deal.builder().agentId(ravi).status(DealStatus.CLOSED_WON).salePrice(new BigDecimal("5000000"))
                .commission(new BigDecimal("100000")).closedAt(inside).build();
        var open = Deal.builder().agentId(ravi).status(DealStatus.OPEN).build();
        open.setCreatedAt(inside);
        var oldWon = Deal.builder().agentId(ravi).status(DealStatus.CLOSED_WON).salePrice(BigDecimal.ONE).closedAt(before).build();
        var meeras = Deal.builder().agentId(meera).status(DealStatus.CLOSED_LOST).closedAt(inside).build();
        when(deals.findAllByTenantId(tenant)).thenReturn(List.of(won, open, oldWon, meeras));

        var all = service.run(viewer(DataScope.ALL, null), ReportType.DEALS, from, to).rows();
        assertThat(all).containsExactly(
                List.of("Meera K", 0L, 0L, 0L, 1L, BigDecimal.ZERO, BigDecimal.ZERO),
                List.of("Ravi S", 1L, 0L, 1L, 0L, new BigDecimal("5000000"), new BigDecimal("100000")),
                List.of("Total", 1L, 0L, 1L, 1L, new BigDecimal("5000000"), new BigDecimal("100000")));

        var own = service.run(viewer(DataScope.OWN, ravi), ReportType.DEALS, from, to).rows();
        assertThat(own).hasSize(2);
        assertThat(own.get(0).get(0)).isEqualTo("Ravi S");
    }

    @Test
    void agentActivityCountsWorkInThePeriod() {
        colleagues();
        when(leads.findAllByTenantId(tenant)).thenReturn(List.of(lead(LeadStatus.NEW, null, ravi, inside)));
        var visit = Appointment.builder().agentId(ravi).status(AppointmentStatus.COMPLETED).scheduledAt(inside).build();
        when(appointments.findAllByTenantId(tenant)).thenReturn(List.of(visit));
        var done = Task.builder().assignedToId(meera).status(TaskStatus.DONE).build();
        done.setUpdatedAt(inside);
        when(tasks.findAllByTenantId(tenant)).thenReturn(List.of(done));
        when(calls.findAllByTenantIdAndQueuedAtGreaterThanEqualAndQueuedAtLessThan(eq(tenant), any(), any()))
                .thenReturn(List.of(VoiceCall.builder().initiatedByUserId(ravi).build()));

        var rows = service.run(viewer(DataScope.ALL, null), ReportType.AGENT_ACTIVITY, from, to).rows();

        assertThat(rows).containsExactly(List.of("Meera K", 0L, 0L, 0L, 0L, 1L, 0L), List.of("Ravi S", 1L, 0L, 1L, 1L, 0L, 1L));
    }

    @Test
    void periodsDefaultToThirtyDaysAndAreChecked() {
        var table = service.run(viewer(DataScope.ALL, null), ReportType.PIPELINE, null, to);
        assertThat(table.from()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThatThrownBy(() -> service.run(viewer(DataScope.ALL, null), ReportType.PIPELINE, to, from))
                .hasMessageContaining("after");
        assertThatThrownBy(() -> service.run(viewer(DataScope.ALL, null), ReportType.PIPELINE, from.minusYears(2), to))
                .hasMessageContaining("year");
        assertThatThrownBy(() -> ReportType.parse("nope")).isInstanceOf(IllegalArgumentException.class);
        assertThat(ReportType.parse("agent-activity")).isEqualTo(ReportType.AGENT_ACTIVITY);
    }

    @Test
    void ownScopeUsesOnlyTheirLeads() {
        var self = UUID.randomUUID();
        service.run(viewer(DataScope.OWN, self), ReportType.PIPELINE, from, to);
        verify(leads).findAllByTenantIdAndAssignedAgentIdIn(tenant, Set.of(self));
        verify(leads, never()).findAllByTenantId(any());
    }

    @Test
    void theAiCallReportComesFromTheCallFigures() {
        var from = java.time.LocalDate.of(2026, 12, 1);
        var to = java.time.LocalDate.of(2026, 12, 19);
        org.mockito.Mockito.when(voiceAnalytics.outcomeRows(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(from),
                org.mockito.ArgumentMatchers.eq(to))).thenReturn(java.util.List.of(java.util.List.of("Result", "Calls"), java.util.List.of("Hot", 2L)));
        var table = service.run(viewer(DataScope.ALL, null), ReportType.AI_CALL_OUTCOMES, from, to);
        org.assertj.core.api.Assertions.assertThat(table.columns()).containsExactly("Result", "Calls");
        org.assertj.core.api.Assertions.assertThat(table.rows()).hasSize(1);
    }
}

package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.model.dto.request.CreateLeadRequest;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.UpdateLeadRequest;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LeadServiceTest {

    private final LeadRepository leadRepository = mock(LeadRepository.class);
    private final TenantUserRepository users = mock(TenantUserRepository.class);
    private final RecordAccess recordAccess = new RecordAccess(users);
    private final UUID tenant = UUID.randomUUID();

    private TenantUser user(DataScope scope, UUID teamId) {
        return new TenantUser(UUID.randomUUID(), "u@x.local", "SALES_AGENT", tenant, "TENANT",
                new TenantAccess(EnumSet.noneOf(Permission.class), scope, teamId, null));
    }

    private Lead lead(UUID assignee) {
        var lead = Lead.builder().tenantId(tenant).firstName("L").assignedAgentId(assignee).status(LeadStatus.NEW).build();
        lead.setId(UUID.randomUUID());
        when(leadRepository.findByIdAndTenantId(lead.getId(), tenant)).thenReturn(Optional.of(lead));
        return lead;
    }
    private final com.fms.hr_crm.tenant.notify.TenantNotifier notifier = org.mockito.Mockito.mock(com.fms.hr_crm.tenant.notify.TenantNotifier.class);
    private final com.fms.hr_crm.tenant.leads.LeadAssignees assignees = mock(com.fms.hr_crm.tenant.leads.LeadAssignees.class);
    private final LeadService leadService = new LeadService(leadRepository, recordAccess, notifier, assignees);

    @Test
    void bulkAssignMovesOnlyVisibleLeadsAndNotifiesOnce() {
        var agent = user(DataScope.OWN, null);
        var target = UUID.randomUUID();
        var mine = lead(agent.getUserId());
        var alreadyTheirs = lead(target);
        var someoneElses = lead(UUID.randomUUID());

        int changed = leadService.bulkAssign(agent,
                List.of(mine.getId(), alreadyTheirs.getId(), someoneElses.getId(), UUID.randomUUID()), target);

        assertThat(changed).isEqualTo(1);
        assertThat(mine.getAssignedAgentId()).isEqualTo(target);
        assertThat(someoneElses.getAssignedAgentId()).isNotEqualTo(target);
        verify(assignees).requireActive(tenant, target);
        verify(notifier).notify(tenant, target, "LEAD_ASSIGNED", "A lead was assigned to you",
                "Open your leads to follow them up.", "/tenant/leads");
    }

    @Test
    void bulkAssignNeedsSomeLeadsAndSaysNothingWhenNoneMove() {
        var admin = user(DataScope.ALL, null);
        assertThatThrownBy(() -> leadService.bulkAssign(admin, List.of(), UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        var target = UUID.randomUUID();
        var theirs = lead(target);
        assertThat(leadService.bulkAssign(admin, List.of(theirs.getId()), target)).isZero();
        verifyNoInteractions(notifier);
    }

    @Test
    void createLeadWithoutStatusDefaultsToNew() {
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));
        var response = leadService.createLead(UUID.randomUUID(), UUID.randomUUID(),
                new CreateLeadRequest("Asha", "K", null, "999", "Website", null, null));
        assertThat(response.status()).isEqualTo(LeadStatus.NEW);
    }

    @Test
    void createLeadKeepsGivenStatusAndAssignsCreator() {
        var agent = UUID.randomUUID();
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));
        var response = leadService.createLead(UUID.randomUUID(), agent,
                new CreateLeadRequest("Asha", null, null, null, null, LeadStatus.QUALIFIED, null));
        assertThat(response.status()).isEqualTo(LeadStatus.QUALIFIED);
        assertThat(response.assignedAgentId()).isEqualTo(agent);
    }

    @Test
    void agentsSeeOnlyTheirOwnLeads() {
        var agent = user(DataScope.OWN, null);
        var mine = lead(agent.getUserId());
        var other = lead(UUID.randomUUID());

        assertThat(leadService.getVisibleLead(agent, mine.getId()).id()).isEqualTo(mine.getId());
        assertThatThrownBy(() -> leadService.getVisibleLead(agent, other.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> leadService.updateVisibleLead(agent, other.getId(),
                new UpdateLeadRequest(null, null, null, null, null, LeadStatus.QUALIFIED, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        leadService.listVisibleLeads(agent);
        verify(leadRepository).findAllByTenantIdAndAssignedAgentIdIn(tenant, Set.of(agent.getUserId()));
    }

    @Test
    void managersSeeTheirTeamsLeadsAndAdminsSeeAll() {
        var teamId = UUID.randomUUID();
        var manager = user(DataScope.TEAM, teamId);
        var teammate = com.fms.hr_crm.tenant.model.entity.TenantUser.builder().authUserId(UUID.randomUUID()).build();
        when(users.findAllByTenantIdAndTeamIdAndStatusNot(tenant, teamId, UserStatus.DELETED)).thenReturn(List.of(teammate));
        var teamLead = lead(teammate.getAuthUserId());

        assertThat(leadService.getVisibleLead(manager, teamLead.getId()).id()).isEqualTo(teamLead.getId());
        assertThatThrownBy(() -> leadService.getVisibleLead(manager, lead(null).getId()))
                .isInstanceOf(ResourceNotFoundException.class);

        leadService.listVisibleLeads(user(DataScope.ALL, null));
        verify(leadRepository).findAllByTenantId(tenant);
    }
}

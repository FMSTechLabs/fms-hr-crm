package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateTeamRequest;
import com.fms.hr_crm.tenant.model.dto.response.TeamResponse;
import com.fms.hr_crm.tenant.model.entity.Team;
import com.fms.hr_crm.tenant.repository.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TeamService {

    private final TeamRepository teamRepository;
    private final com.fms.hr_crm.tenant.billing.PlanGuard planGuard;

    public List<TeamResponse> listTeams(UUID tenantId) {
        log.info("Listing teams for tenant {}", tenantId);
        return teamRepository.findAllByTenantId(tenantId).stream()
                .map(TeamResponse::from)
                .toList();
    }

    public TeamResponse getTeam(UUID tenantId, UUID teamId) {
        return TeamResponse.from(findOrThrow(tenantId, teamId));
    }

    @Transactional
    public TeamResponse createTeam(UUID tenantId, CreateTeamRequest request) {
        log.info("Creating team {} for tenant {}", request.name(), tenantId);
        planGuard.assertCanAddTeam(tenantId);
        var team = Team.builder()
                .tenantId(tenantId)
                .name(request.name())
                .description(request.description())
                .leadAgentId(request.leadAgentId())
                .build();
        return TeamResponse.from(teamRepository.save(team));
    }

    @Transactional
    public TeamResponse updateTeam(UUID tenantId, UUID teamId, CreateTeamRequest request) {
        log.info("Updating team {} for tenant {}", teamId, tenantId);
        var team = findOrThrow(tenantId, teamId);
        team.setName(request.name());
        if (request.description() != null) team.setDescription(request.description());
        if (request.leadAgentId() != null) team.setLeadAgentId(request.leadAgentId());
        return TeamResponse.from(teamRepository.save(team));
    }

    @Transactional
    public void deleteTeam(UUID tenantId, UUID teamId) {
        log.info("Deleting team {} for tenant {}", teamId, tenantId);
        var team = findOrThrow(tenantId, teamId);
        teamRepository.delete(team);
    }

    private Team findOrThrow(UUID tenantId, UUID teamId) {
        return teamRepository.findByIdAndTenantId(teamId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Team", teamId));
    }
}

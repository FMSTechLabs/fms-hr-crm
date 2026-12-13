package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.Team;

import java.time.LocalDateTime;
import java.util.UUID;

public record TeamResponse(
        UUID id,
        UUID tenantId,
        String name,
        String description,
        UUID leadAgentId,
        LocalDateTime createdAt
) {
    public static TeamResponse from(Team t) {
        return new TeamResponse(t.getId(), t.getTenantId(), t.getName(),
                t.getDescription(), t.getLeadAgentId(), t.getCreatedAt());
    }
}

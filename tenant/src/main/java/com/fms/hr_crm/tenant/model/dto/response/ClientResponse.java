package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.Client;

import java.time.LocalDateTime;
import java.util.UUID;

public record ClientResponse(
        UUID id,
        UUID tenantId,
        String firstName,
        String lastName,
        String email,
        String phone,
        UUID leadId,
        UUID assignedAgentId,
        LocalDateTime createdAt
) {
    public static ClientResponse from(Client c) {
        return new ClientResponse(c.getId(), c.getTenantId(), c.getFirstName(), c.getLastName(),
                c.getEmail(), c.getPhone(), c.getLeadId(), c.getAssignedAgentId(), c.getCreatedAt());
    }
}

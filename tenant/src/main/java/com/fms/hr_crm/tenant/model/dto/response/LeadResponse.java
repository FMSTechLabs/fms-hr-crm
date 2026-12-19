package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record LeadResponse(
        UUID id,
        UUID tenantId,
        String firstName,
        String lastName,
        String email,
        String phone,
        String source,
        LeadStatus status,
        UUID assignedAgentId,
        String notes,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String interestLevel,
        int aiCallCount,
        java.time.Instant aiLastCallAt,
        boolean doNotCall
) {
    public static LeadResponse from(Lead l) {
        return new LeadResponse(l.getId(), l.getTenantId(), l.getFirstName(), l.getLastName(),
                l.getEmail(), l.getPhone(), l.getSource(), l.getStatus(),
                l.getAssignedAgentId(), l.getNotes(), l.getCreatedAt(), l.getUpdatedAt(),
                l.getInterestLevel(), l.getAiCallCount(), l.getAiLastCallAt(), l.isDoNotCall());
    }
}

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
        boolean doNotCall,
        AiInsight aiInsight
) {
    /** The AI's latest view of the lead; null until it was first asked for. */
    public record AiInsight(String status, Integer score, String label, String reason, String nextAction,
                            java.time.LocalDate followUpOn, java.time.Instant scoredAt) {
    }

    public static LeadResponse from(Lead l) {
        return new LeadResponse(l.getId(), l.getTenantId(), l.getFirstName(), l.getLastName(),
                l.getEmail(), l.getPhone(), l.getSource(), l.getStatus(),
                l.getAssignedAgentId(), l.getNotes(), l.getCreatedAt(), l.getUpdatedAt(),
                l.getInterestLevel(), l.getAiCallCount(), l.getAiLastCallAt(), l.isDoNotCall(),
                l.getAiInsightStatus() == null ? null : new AiInsight(l.getAiInsightStatus(), l.getAiScore(), l.getAiScoreLabel(),
                        l.getAiScoreReason(), l.getAiNextAction(), l.getAiFollowUpOn(), l.getAiScoredAt()));
    }
}

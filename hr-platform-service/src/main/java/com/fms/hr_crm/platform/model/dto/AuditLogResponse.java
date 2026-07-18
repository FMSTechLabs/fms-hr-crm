package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.model.entity.AuditLog;

import java.time.LocalDateTime;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        UUID tenantId,
        String actorEmail,
        String action,
        String details,
        LocalDateTime createdAt
) {
    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getTenantId(),
                log.getActorEmail(),
                log.getAction(),
                log.getDetails(),
                log.getCreatedAt()
        );
    }
}
package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.Note;

import java.time.LocalDateTime;
import java.util.UUID;

public record NoteResponse(
        UUID id,
        UUID tenantId,
        String entityType,
        UUID entityId,
        String content,
        UUID authorId,
        LocalDateTime createdAt
) {
    public static NoteResponse from(Note n) {
        return new NoteResponse(n.getId(), n.getTenantId(), n.getEntityType(), n.getEntityId(),
                n.getContent(), n.getAuthorId(), n.getCreatedAt());
    }
}

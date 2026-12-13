package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record TaskResponse(
        UUID id,
        UUID tenantId,
        String title,
        String description,
        TaskStatus status,
        UUID assignedToId,
        LocalDate dueDate,
        String entityType,
        UUID entityId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static TaskResponse from(Task t) {
        return new TaskResponse(t.getId(), t.getTenantId(), t.getTitle(), t.getDescription(),
                t.getStatus(), t.getAssignedToId(), t.getDueDate(), t.getEntityType(),
                t.getEntityId(), t.getCreatedAt(), t.getUpdatedAt());
    }
}

package com.fms.hr_crm.tenant.model.dto.request;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;
import java.util.UUID;

public record CreateTaskRequest(
        @NotBlank String title,
        String description,
        UUID assignedToId,
        LocalDate dueDate,
        String entityType,
        UUID entityId
) {}

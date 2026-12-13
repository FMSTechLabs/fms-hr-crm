package com.fms.hr_crm.tenant.model.dto.request;

import com.fms.hr_crm.tenant.model.enums.TaskStatus;

import java.time.LocalDate;
import java.util.UUID;

public record UpdateTaskRequest(
        String title,
        String description,
        TaskStatus status,
        UUID assignedToId,
        LocalDate dueDate
) {}

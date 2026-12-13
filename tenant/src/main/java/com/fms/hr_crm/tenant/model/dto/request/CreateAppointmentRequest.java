package com.fms.hr_crm.tenant.model.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.UUID;

public record CreateAppointmentRequest(
        @NotNull UUID clientId,
        UUID propertyId,
        @NotNull LocalDateTime scheduledAt,
        String notes
) {}

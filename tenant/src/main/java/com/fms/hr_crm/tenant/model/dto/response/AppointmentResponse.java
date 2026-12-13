package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.Appointment;
import com.fms.hr_crm.tenant.model.enums.AppointmentStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record AppointmentResponse(
        UUID id,
        UUID tenantId,
        UUID clientId,
        UUID propertyId,
        UUID agentId,
        LocalDateTime scheduledAt,
        AppointmentStatus status,
        String notes,
        LocalDateTime createdAt
) {
    public static AppointmentResponse from(Appointment a) {
        return new AppointmentResponse(a.getId(), a.getTenantId(), a.getClientId(), a.getPropertyId(),
                a.getAgentId(), a.getScheduledAt(), a.getStatus(), a.getNotes(), a.getCreatedAt());
    }
}

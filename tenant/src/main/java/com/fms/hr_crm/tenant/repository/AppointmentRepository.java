package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
    List<Appointment> findAllByTenantId(UUID tenantId);
    Optional<Appointment> findByIdAndTenantId(UUID id, UUID tenantId);
    List<Appointment> findAllByTenantIdAndAgentId(UUID tenantId, UUID agentId);
    List<Appointment> findAllByTenantIdAndClientId(UUID tenantId, UUID clientId);
    List<Appointment> findAllByTenantIdAndPropertyId(UUID tenantId, UUID propertyId);
    List<Appointment> findAllByTenantIdAndStatusAndScheduledAtBetweenAndReminderSentAtIsNull(
            UUID tenantId, com.fms.hr_crm.tenant.model.enums.AppointmentStatus status,
            java.time.LocalDateTime from, java.time.LocalDateTime to);
}

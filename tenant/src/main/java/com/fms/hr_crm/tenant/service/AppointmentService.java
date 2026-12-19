package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateAppointmentRequest;
import com.fms.hr_crm.tenant.model.dto.response.AppointmentResponse;
import com.fms.hr_crm.tenant.model.entity.Appointment;
import com.fms.hr_crm.tenant.model.enums.AppointmentStatus;
import com.fms.hr_crm.tenant.repository.AppointmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;

    public List<AppointmentResponse> listAppointments(UUID tenantId) {
        log.debug("Listing appointments for tenant {}", tenantId);
        return appointmentRepository.findAllByTenantId(tenantId).stream()
                .map(AppointmentResponse::from)
                .toList();
    }

    public List<AppointmentResponse> listMyAppointments(UUID tenantId, UUID agentId) {
        return appointmentRepository.findAllByTenantIdAndAgentId(tenantId, agentId).stream()
                .map(AppointmentResponse::from)
                .toList();
    }

    public AppointmentResponse getAppointment(UUID tenantId, UUID appointmentId) {
        return AppointmentResponse.from(findOrThrow(tenantId, appointmentId));
    }

    @Transactional
    public AppointmentResponse createAppointment(UUID tenantId, UUID agentId, CreateAppointmentRequest request) {
        log.info("Creating appointment for tenant {}, agent {}", tenantId, agentId);
        var appointment = Appointment.builder()
                .tenantId(tenantId)
                .clientId(request.clientId())
                .propertyId(request.propertyId())
                .agentId(agentId)
                .scheduledAt(request.scheduledAt())
                .notes(request.notes())
                .build();
        return AppointmentResponse.from(appointmentRepository.save(appointment));
    }

    @Transactional
    public AppointmentResponse updateStatus(UUID tenantId, UUID appointmentId, AppointmentStatus status) {
        log.info("Updating appointment {} status to {} for tenant {}", appointmentId, status, tenantId);
        var appointment = findOrThrow(tenantId, appointmentId);
        appointment.setStatus(status);
        return AppointmentResponse.from(appointmentRepository.save(appointment));
    }

    @Transactional
    public void deleteAppointment(UUID tenantId, UUID appointmentId) {
        log.info("Deleting appointment {} for tenant {}", appointmentId, tenantId);
        appointmentRepository.delete(findOrThrow(tenantId, appointmentId));
    }

    private Appointment findOrThrow(UUID tenantId, UUID appointmentId) {
        return appointmentRepository.findByIdAndTenantId(appointmentId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", appointmentId));
    }
}

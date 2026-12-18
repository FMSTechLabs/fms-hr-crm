package com.fms.hr_crm.tenant.account;

import com.fms.hr_crm.common.event.TenantAuditEvent;
import com.fms.hr_crm.tenant.model.dto.account.NotificationSettingsDto;
import com.fms.hr_crm.tenant.model.entity.NotificationSettings;
import com.fms.hr_crm.tenant.repository.NotificationSettingsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/** Which emails the agency wants. Until someone saves them, the defaults apply. */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationSettingsService {

    private final NotificationSettingsRepository repository;
    private final ApplicationEventPublisher publisher;

    @Transactional(readOnly = true)
    public NotificationSettingsDto get(UUID tenantId) {
        return NotificationSettingsDto.from(repository.findByTenantId(tenantId).orElseGet(() -> defaults(tenantId)));
    }

    @Transactional
    public NotificationSettingsDto update(UUID tenantId, NotificationSettingsDto request, String actor) {
        var settings = repository.findByTenantId(tenantId).orElseGet(() -> defaults(tenantId));
        settings.setLeadAssigned(request.leadAssigned());
        settings.setAppointmentReminders(request.appointmentReminders());
        settings.setTaskDue(request.taskDue());
        settings.setDailySummary(request.dailySummary());
        settings.setBillingAlerts(request.billingAlerts());
        settings.setBillingEmail(request.billingEmail() == null || request.billingEmail().isBlank()
                ? null : request.billingEmail().trim());
        settings.setUpdatedAt(LocalDateTime.now());
        settings.setUpdatedBy(actor);
        var saved = repository.save(settings);
        log.info("Notification settings of tenant {} updated by {}", tenantId, actor);
        publisher.publishEvent(new TenantAuditEvent(tenantId, actor, "NOTIFICATION_SETTINGS_UPDATED",
                "Notification settings updated"));
        return NotificationSettingsDto.from(saved);
    }

    private static NotificationSettings defaults(UUID tenantId) {
        var settings = new NotificationSettings();
        settings.setTenantId(tenantId);
        return settings;
    }
}

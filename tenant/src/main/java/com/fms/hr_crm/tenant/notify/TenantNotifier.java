package com.fms.hr_crm.tenant.notify;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.event.UserNotificationEvent;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Tells a colleague about something in the CRM (a lead assigned to them, a reminder). The notification module stores
 * it in their inbox and emails it if they chose that and the agency has not switched that email off. People without
 * a sign-in or no longer active are skipped.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantNotifier {

    private final TenantUserRepository users;
    private final TenantDirectoryApi directory;
    private final ApplicationEventPublisher publisher;
    private final com.fms.hr_crm.tenant.repository.NotificationSettingsRepository agencySettings;

    /**
     * Notifies the colleague with this sign-in id (the value CRM records store as assignee). Returns whether a
     * notification was published.
     */
    public boolean notify(UUID tenantId, UUID authUserId, String category, String title, String body, String link) {
        if (authUserId == null) {
            return false;
        }
        var user = users.findByAuthUserIdAndTenantId(authUserId, tenantId).orElse(null);
        if (user == null || user.getAuthUserId() == null || user.getStatus() != UserStatus.ACTIVE) {
            log.debug("No notification for user {}: no active profile", authUserId);
            return false;
        }
        var email = agencyAllowsEmail(tenantId, category) ? user.getEmail() : null;
        publisher.publishEvent(new UserNotificationEvent(user.getAuthUserId(), tenantId, category, title, body, link,
                email, brand(tenantId)));
        log.debug("{} notification for user {}", category, authUserId);
        return true;
    }

    /** The agency's own email switches (account notification settings); without settings every email is allowed. */
    private boolean agencyAllowsEmail(UUID tenantId, String category) {
        var settings = agencySettings.findByTenantId(tenantId).orElse(null);
        if (settings == null) {
            return true;
        }
        return switch (category) {
            case "LEAD_ASSIGNED" -> settings.isLeadAssigned();
            case "APPOINTMENT_REMINDER" -> settings.isAppointmentReminders();
            case "TASK_REMINDER" -> settings.isTaskDue();
            default -> true;
        };
    }

    private String brand(UUID tenantId) {
        try {
            return directory.getTenantStatus(tenantId).name();
        } catch (RuntimeException e) {
            log.debug("Tenant name unavailable for {}: {}", tenantId, e.getMessage());
            return null;
        }
    }
}

package com.fms.hr_crm.tenant.model.dto.account;

import com.fms.hr_crm.tenant.model.entity.NotificationSettings;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** Which emails the agency wants (read and update). */
public record NotificationSettingsDto(
        boolean leadAssigned,
        boolean appointmentReminders,
        boolean taskDue,
        boolean dailySummary,
        boolean billingAlerts,
        @Email @Size(max = 255) String billingEmail
) {
    public static NotificationSettingsDto from(NotificationSettings s) {
        return new NotificationSettingsDto(s.isLeadAssigned(), s.isAppointmentReminders(), s.isTaskDue(),
                s.isDailySummary(), s.isBillingAlerts(), s.getBillingEmail());
    }
}

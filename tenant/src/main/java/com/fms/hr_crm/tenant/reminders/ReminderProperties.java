package com.fms.hr_crm.tenant.reminders;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Reminders for appointments and tasks ({@code app.reminders}).
 *
 * @param enabled         whether the scheduled check runs
 * @param pollDelay       time between checks
 * @param appointmentLead how long before an appointment its agent is reminded
 * @param taskHour        the hour (agency's time zone) from which reminders for tasks due that day go out
 */
@ConfigurationProperties("app.reminders")
public record ReminderProperties(Boolean enabled, Duration pollDelay, Duration appointmentLead, Integer taskHour) {

    public ReminderProperties {
        enabled = enabled == null || enabled;
        pollDelay = pollDelay == null ? Duration.ofMinutes(1) : pollDelay;
        appointmentLead = appointmentLead == null ? Duration.ofHours(1) : appointmentLead;
        taskHour = taskHour == null ? 8 : Math.max(0, Math.min(23, taskHour));
    }
}

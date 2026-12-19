package com.fms.hr_crm.tenant.reminders;

import com.fms.hr_crm.tenant.model.entity.Appointment;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.AppointmentStatus;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import com.fms.hr_crm.tenant.notify.TenantNotifier;
import com.fms.hr_crm.tenant.repository.AppointmentRepository;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.CompanySettingsRepository;
import com.fms.hr_crm.tenant.repository.PropertyRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.UUID;

/**
 * Sends the reminders of one organisation that are due: appointments starting soon (to their agent) and open tasks
 * due today or earlier (to their assignee, from the configured hour). Times are the agency's wall-clock times, in
 * the time zone of its company settings. Each reminder goes out once.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReminderService {

    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMM, h:mm a", java.util.Locale.ENGLISH);

    private final AppointmentRepository appointments;
    private final TaskRepository tasks;
    private final ClientRepository clients;
    private final PropertyRepository properties;
    private final CompanySettingsRepository companySettings;
    private final TenantNotifier notifier;
    private final ReminderProperties props;
    private final Clock clock;

    public record Sent(int appointments, int tasks) {
    }

    /** Must run with the organisation's schema selected. */
    @Transactional
    public Sent sendDue(UUID tenantId) {
        var now = LocalDateTime.now(clock.withZone(zone(tenantId)));
        int sentAppointments = 0;
        for (var a : appointments.findAllByTenantIdAndStatusAndScheduledAtBetweenAndReminderSentAtIsNull(
                tenantId, AppointmentStatus.SCHEDULED, now, now.plus(props.appointmentLead()))) {
            notifier.notify(tenantId, a.getAgentId(), "APPOINTMENT_REMINDER",
                    "Appointment at " + a.getScheduledAt().format(TIME), describe(tenantId, a), "/tenant/appointments");
            a.setReminderSentAt(now);
            sentAppointments++;
        }
        int sentTasks = 0;
        if (now.getHour() >= props.taskHour()) {
            var today = now.toLocalDate();
            for (var t : tasks.findAllByTenantIdAndStatusInAndDueDateLessThanEqualAndReminderSentAtIsNull(
                    tenantId, EnumSet.of(TaskStatus.TODO, TaskStatus.IN_PROGRESS), today)) {
                notifier.notify(tenantId, t.getAssignedToId(), "TASK_REMINDER",
                        (t.getDueDate().isBefore(today) ? "Overdue task: " : "Task due today: ") + t.getTitle(),
                        body(t), "/tenant/tasks");
                t.setReminderSentAt(now);
                sentTasks++;
            }
        }
        if (sentAppointments + sentTasks > 0) {
            log.info("Reminders in tenant {}: {} appointments, {} tasks", tenantId, sentAppointments, sentTasks);
        }
        return new Sent(sentAppointments, sentTasks);
    }

    private String describe(UUID tenantId, Appointment a) {
        var client = clients.findByIdAndTenantId(a.getClientId(), tenantId)
                .map(c -> ((c.getFirstName() + " " + (c.getLastName() == null ? "" : c.getLastName())).strip()))
                .orElse("a client");
        var text = new StringBuilder("With ").append(client);
        if (a.getPropertyId() != null) {
            properties.findByIdAndTenantId(a.getPropertyId(), tenantId).ifPresent(p -> text.append(" at ").append(p.getTitle()));
        }
        if (a.getNotes() != null && !a.getNotes().isBlank()) {
            text.append(". ").append(a.getNotes().strip());
        }
        return text.toString();
    }

    private static String body(Task t) {
        return t.getDescription() == null || t.getDescription().isBlank() ? "Due " + t.getDueDate() : t.getDescription();
    }

    private ZoneId zone(UUID tenantId) {
        var name = companySettings.findByTenantId(tenantId).map(s -> s.getTimezone()).orElse(null);
        if (name == null || name.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(name);
        } catch (DateTimeException e) {
            log.warn("Tenant {} has an unknown time zone '{}'; reminders use UTC", tenantId, name);
            return ZoneOffset.UTC;
        }
    }
}

package com.fms.hr_crm.tenant.reminders;

import com.fms.hr_crm.tenant.model.entity.Appointment;
import com.fms.hr_crm.tenant.model.entity.Client;
import com.fms.hr_crm.tenant.model.entity.CompanySettings;
import com.fms.hr_crm.tenant.model.entity.Property;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.AppointmentStatus;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import com.fms.hr_crm.tenant.notify.TenantNotifier;
import com.fms.hr_crm.tenant.repository.AppointmentRepository;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.CompanySettingsRepository;
import com.fms.hr_crm.tenant.repository.PropertyRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ReminderServiceTest {

    private final AppointmentRepository appointments = mock(AppointmentRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final ClientRepository clients = mock(ClientRepository.class);
    private final PropertyRepository properties = mock(PropertyRepository.class);
    private final CompanySettingsRepository settings = mock(CompanySettingsRepository.class);
    private final TenantNotifier notifier = mock(TenantNotifier.class);
    private final UUID tenant = UUID.randomUUID();
    // 04:00 UTC is 09:30 in India
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T04:00:00Z"), ZoneOffset.UTC);

    private ReminderService service(Integer taskHour) {
        return new ReminderService(appointments, tasks, clients, properties, settings, notifier,
                new ReminderProperties(null, null, Duration.ofHours(1), taskHour), clock);
    }

    private void zone(String zone) {
        var s = new CompanySettings();
        s.setTimezone(zone);
        when(settings.findByTenantId(tenant)).thenReturn(Optional.of(s));
    }

    @Test
    void appointmentsStartingWithinTheHourOfTheAgencysTimeAreRemindedOnce() {
        zone("Asia/Kolkata");
        var now = LocalDateTime.of(2026, 12, 19, 9, 30);
        var agent = UUID.randomUUID();
        var clientId = UUID.randomUUID();
        var propertyId = UUID.randomUUID();
        var visit = Appointment.builder().agentId(agent).clientId(clientId).propertyId(propertyId)
                .scheduledAt(now.plusMinutes(40)).notes("bring keys").build();
        when(appointments.findAllByTenantIdAndStatusAndScheduledAtBetweenAndReminderSentAtIsNull(
                tenant, AppointmentStatus.SCHEDULED, now, now.plusHours(1))).thenReturn(List.of(visit));
        when(clients.findByIdAndTenantId(clientId, tenant)).thenReturn(Optional.of(Client.builder().firstName("Asha").lastName("K").build()));
        when(properties.findByIdAndTenantId(propertyId, tenant)).thenReturn(Optional.of(Property.builder().title("Flat 4B").build()));

        var sent = service(8).sendDue(tenant);

        assertThat(sent.appointments()).isEqualTo(1);
        assertThat(visit.getReminderSentAt()).isEqualTo(now);
        verify(notifier).notify(tenant, agent, "APPOINTMENT_REMINDER", "Appointment at 19 Dec, 10:10 AM",
                "With Asha K at Flat 4B. bring keys", "/tenant/appointments");
    }

    @Test
    void openTasksDueTodayOrEarlierAreRemindedFromTheConfiguredHour() {
        zone("Asia/Kolkata");
        var today = LocalDate.of(2026, 12, 19);
        var owner = UUID.randomUUID();
        var dueToday = Task.builder().title("Send brochure").assignedToId(owner).dueDate(today).build();
        var overdue = Task.builder().title("Call back").description("about the 3BHK").assignedToId(owner).dueDate(today.minusDays(2)).build();
        when(tasks.findAllByTenantIdAndStatusInAndDueDateLessThanEqualAndReminderSentAtIsNull(eq(tenant), anyCollection(), eq(today)))
                .thenReturn(List.of(dueToday, overdue));

        var sent = service(9).sendDue(tenant);

        assertThat(sent.tasks()).isEqualTo(2);
        verify(notifier).notify(tenant, owner, "TASK_REMINDER", "Task due today: Send brochure", "Due 2026-12-19", "/tenant/tasks");
        verify(notifier).notify(tenant, owner, "TASK_REMINDER", "Overdue task: Call back", "about the 3BHK", "/tenant/tasks");
        assertThat(overdue.getReminderSentAt()).isNotNull();
        verify(tasks).findAllByTenantIdAndStatusInAndDueDateLessThanEqualAndReminderSentAtIsNull(
                eq(tenant), eq(java.util.EnumSet.of(TaskStatus.TODO, TaskStatus.IN_PROGRESS)), eq(today));
    }

    @Test
    void beforeTheTaskHourOnlyAppointmentsAreChecked() {
        zone("Asia/Kolkata"); // 09:30 there
        service(10).sendDue(tenant);
        verifyNoInteractions(tasks);
    }

    @Test
    void anUnknownOrMissingTimeZoneFallsBackToUtc() {
        zone("Mars/Base");
        var utcNow = LocalDateTime.of(2026, 12, 19, 4, 0);
        service(8).sendDue(tenant);
        verify(appointments).findAllByTenantIdAndStatusAndScheduledAtBetweenAndReminderSentAtIsNull(
                tenant, AppointmentStatus.SCHEDULED, utcNow, utcNow.plusHours(1));
        verifyNoInteractions(tasks); // 04:00 UTC is before 08:00
        verify(notifier, never()).notify(any(), any(), anyString(), anyString(), any(), any());

        when(settings.findByTenantId(tenant)).thenReturn(Optional.empty());
        assertThat(service(8).sendDue(tenant)).isEqualTo(new ReminderService.Sent(0, 0));
    }

    @Test
    void propertiesHaveSafeDefaults() {
        var p = new ReminderProperties(null, null, null, 40);
        assertThat(p.enabled()).isTrue();
        assertThat(p.pollDelay()).isEqualTo(Duration.ofMinutes(1));
        assertThat(p.appointmentLead()).isEqualTo(Duration.ofHours(1));
        assertThat(p.taskHour()).isEqualTo(23);
    }
}

package com.fms.hr_crm.tenant.timeline;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.entity.Appointment;
import com.fms.hr_crm.tenant.model.entity.Client;
import com.fms.hr_crm.tenant.model.entity.Deal;
import com.fms.hr_crm.tenant.model.entity.Note;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.AppointmentStatus;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.DealStatus;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import com.fms.hr_crm.tenant.repository.AppointmentRepository;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.DealRepository;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.timeline.RecordVisibility.VisibleRecord;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static com.fms.hr_crm.tenant.timeline.TimelineFixtures.TENANT;
import static com.fms.hr_crm.tenant.timeline.TimelineFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ActivityTimelineServiceTest {

    private final RecordVisibility visibility = mock(RecordVisibility.class);
    private final NoteRepository notes = mock(NoteRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final AppointmentRepository appointments = mock(AppointmentRepository.class);
    private final DealRepository deals = mock(DealRepository.class);
    private final ClientRepository clients = mock(ClientRepository.class);
    private final VoiceCallRepository calls = mock(VoiceCallRepository.class);
    private final ActivityTimelineService service = new ActivityTimelineService(visibility, notes, tasks, appointments,
            deals, clients, calls);
    private final LocalDateTime base = LocalDateTime.of(2026, 12, 1, 10, 0);

    private void record(RecordType type, UUID id) {
        when(visibility.require(any(), eq(type), eq(id))).thenReturn(new VisibleRecord(type, id, "X", null, base));
    }

    @Test
    void aLeadsTimelineHasNotesTasksCallsAndConversionNewestFirst() {
        var id = UUID.randomUUID();
        record(RecordType.LEAD, id);
        var note = Note.builder().content("x".repeat(400)).build();
        note.setCreatedAt(base.plusDays(1));
        var task = Task.builder().title("Call back").status(TaskStatus.TODO).dueDate(LocalDate.of(2026, 12, 5)).build();
        task.setCreatedAt(base.plusDays(2));
        var call = VoiceCall.builder().status(VoiceCallStatus.NO_ANSWER).queuedAt(Instant.parse("2026-12-03T10:00:00Z")).build();
        var client = Client.builder().firstName("Asha").build();
        client.setCreatedAt(base.plusDays(4));
        when(notes.findAllByTenantIdAndEntityTypeAndEntityId(TENANT, "LEAD", id)).thenReturn(List.of(note));
        when(tasks.findAllByTenantIdAndEntityTypeAndEntityId(TENANT, "LEAD", id)).thenReturn(List.of(task));
        when(calls.findTop20ByTenantIdAndLeadIdOrderByCreatedAtDesc(TENANT, id)).thenReturn(List.of(call));
        when(clients.findAllByTenantIdAndLeadId(TENANT, id)).thenReturn(List.of(client));

        var entries = service.timeline(user(DataScope.ALL, Permission.LEADS_VIEW), RecordType.LEAD, id);

        assertThat(entries).extracting(TimelineEntry::kind).containsExactly("CLIENT", "CALL", "TASK", "NOTE", "CREATED");
        assertThat(entries.get(1).title()).isEqualTo("AI call no answer");
        assertThat(entries.get(2).detail()).isEqualTo("TODO, due 2026-12-05");
        assertThat(entries.get(3).detail()).hasSize(ActivityTimelineService.NOTE_PREVIEW + 1);
        assertThat(entries.get(4).title()).isEqualTo("Lead added");
    }

    @Test
    void clientsAndPropertiesShowAppointmentsAndDeals() {
        var clientId = UUID.randomUUID();
        var propertyId = UUID.randomUUID();
        record(RecordType.CLIENT, clientId);
        record(RecordType.PROPERTY, propertyId);
        var visit = Appointment.builder().status(AppointmentStatus.COMPLETED).scheduledAt(base.plusDays(1)).notes("liked it").build();
        var deal = Deal.builder().status(DealStatus.CLOSED_WON).salePrice(new BigDecimal("4500000.00")).closedAt(base.plusDays(2)).build();
        when(appointments.findAllByTenantIdAndClientId(TENANT, clientId)).thenReturn(List.of(visit));
        when(deals.findAllByTenantIdAndClientId(TENANT, clientId)).thenReturn(List.of(deal));
        when(appointments.findAllByTenantIdAndPropertyId(TENANT, propertyId)).thenReturn(List.of(visit));
        when(deals.findAllByTenantIdAndPropertyId(TENANT, propertyId)).thenReturn(List.of());

        var client = service.timeline(user(DataScope.ALL), RecordType.CLIENT, clientId);
        assertThat(client).extracting(TimelineEntry::title)
                .containsExactly("Deal closed won", "Appointment completed", "Client added");
        assertThat(client.get(0).detail()).isEqualTo("Price 4500000");

        var property = service.timeline(user(DataScope.ALL), RecordType.PROPERTY, propertyId);
        assertThat(property).extracting(TimelineEntry::title).containsExactly("Appointment completed", "Property listed");
        verifyNoInteractions(calls);
    }
}

package com.fms.hr_crm.tenant.timeline;

import com.fms.hr_crm.tenant.model.entity.Appointment;
import com.fms.hr_crm.tenant.model.entity.Deal;
import com.fms.hr_crm.tenant.model.entity.Note;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.repository.AppointmentRepository;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.DealRepository;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.timeline.RecordVisibility.VisibleRecord;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Everything that happened to a lead, client or property, newest first: when it was added, its notes and tasks, and
 * for leads the AI calls and the clients made from it; for clients and properties the appointments and deals.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ActivityTimelineService {

    static final int NOTE_PREVIEW = 300;

    private final RecordVisibility visibility;
    private final NoteRepository notes;
    private final TaskRepository tasks;
    private final AppointmentRepository appointments;
    private final DealRepository deals;
    private final ClientRepository clients;
    private final VoiceCallRepository calls;

    @Transactional(readOnly = true)
    public List<TimelineEntry> timeline(TenantUser user, RecordType type, UUID id) {
        var record = visibility.require(user, type, id);
        var tenantId = user.getTenantId();
        var entries = new ArrayList<TimelineEntry>();
        entries.add(new TimelineEntry("CREATED", record.createdAt(), created(record), null, id));
        notes.findAllByTenantIdAndEntityTypeAndEntityId(tenantId, type.name(), id).forEach(n -> entries.add(note(n)));
        tasks.findAllByTenantIdAndEntityTypeAndEntityId(tenantId, type.name(), id).forEach(t -> entries.add(task(t)));
        switch (type) {
            case LEAD -> {
                calls.findTop20ByTenantIdAndLeadIdOrderByCreatedAtDesc(tenantId, id).forEach(c -> entries.add(call(c)));
                clients.findAllByTenantIdAndLeadId(tenantId, id).forEach(c -> entries.add(new TimelineEntry("CLIENT",
                        c.getCreatedAt(), "Became a client: " + RecordVisibility.name(c.getFirstName(), c.getLastName()),
                        null, c.getId())));
            }
            case CLIENT -> {
                appointments.findAllByTenantIdAndClientId(tenantId, id).forEach(a -> entries.add(appointment(a)));
                deals.findAllByTenantIdAndClientId(tenantId, id).forEach(d -> entries.add(deal(d)));
            }
            case PROPERTY -> {
                appointments.findAllByTenantIdAndPropertyId(tenantId, id).forEach(a -> entries.add(appointment(a)));
                deals.findAllByTenantIdAndPropertyId(tenantId, id).forEach(d -> entries.add(deal(d)));
            }
        }
        entries.sort(Comparator.comparing(TimelineEntry::at, Comparator.nullsLast(Comparator.reverseOrder())));
        log.debug("Timeline of {} {}: {} entries", type, id, entries.size());
        return entries;
    }

    private static String created(VisibleRecord record) {
        return switch (record.type()) {
            case LEAD -> "Lead added";
            case CLIENT -> "Client added";
            case PROPERTY -> "Property listed";
        };
    }

    private static TimelineEntry note(Note n) {
        var text = n.getContent();
        return new TimelineEntry("NOTE", n.getCreatedAt(), "Note",
                text.length() > NOTE_PREVIEW ? text.substring(0, NOTE_PREVIEW) + "…" : text, n.getId());
    }

    private static TimelineEntry task(Task t) {
        var detail = t.getStatus() + (t.getDueDate() == null ? "" : ", due " + t.getDueDate());
        return new TimelineEntry("TASK", t.getCreatedAt(), "Task: " + t.getTitle(), detail, t.getId());
    }

    private static TimelineEntry appointment(Appointment a) {
        return new TimelineEntry("APPOINTMENT", a.getScheduledAt(), "Appointment " + words(a.getStatus()),
                a.getNotes(), a.getId());
    }

    private static TimelineEntry deal(Deal d) {
        var at = d.getClosedAt() != null ? d.getClosedAt() : d.getCreatedAt();
        return new TimelineEntry("DEAL", at, "Deal " + words(d.getStatus()),
                d.getSalePrice() == null ? null : "Price " + money(d.getSalePrice()), d.getId());
    }

    private static TimelineEntry call(VoiceCall c) {
        Instant at = c.getEndedAt() != null ? c.getEndedAt() : c.getQueuedAt();
        var detail = c.getSummary() != null ? c.getSummary() : c.getOutcome();
        return new TimelineEntry("CALL", at == null ? null : LocalDateTime.ofInstant(at, ZoneId.systemDefault()),
                "AI call " + words(c.getStatus()), detail, c.getId());
    }

    private static String words(Enum<?> value) {
        return value.name().toLowerCase().replace('_', ' ');
    }

    private static String money(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}

package com.fms.hr_crm.tenant.ai;

import com.fms.hr_crm.common.api.ai.LeadFacts;
import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Collects what the CRM knows about a lead for the AI, leaving out contact details (name, phone, email): status,
 * source, interest, call history, open tasks, the latest notes and call summaries, each shortened.
 */
@Component
@RequiredArgsConstructor
public class LeadFactsBuilder {

    static final int MAX_ITEMS = 5;
    static final int MAX_CHARS = 400;

    private final NoteRepository notes;
    private final TaskRepository tasks;
    private final VoiceCallRepository calls;
    private final Clock clock;

    public LeadFacts build(Lead lead) {
        var tenantId = lead.getTenantId();
        var now = clock.instant();
        var leadNotes = notes.findAllByTenantIdAndEntityTypeAndEntityId(tenantId, "LEAD", lead.getId()).stream()
                .sorted(Comparator.comparing(BaseEntity::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        var noteTexts = new ArrayList<String>();
        leadNotes.stream().map(n -> n.getContent()).filter(Objects::nonNull).limit(MAX_ITEMS).forEach(t -> noteTexts.add(shorten(t)));
        if (lead.getNotes() != null && !lead.getNotes().isBlank() && noteTexts.size() < MAX_ITEMS) {
            noteTexts.add(shorten(lead.getNotes()));
        }
        var leadCalls = calls.findTop20ByTenantIdAndLeadIdOrderByCreatedAtDesc(tenantId, lead.getId());
        var summaries = leadCalls.stream()
                .filter(c -> c.getSummary() != null && !c.getSummary().isBlank())
                .limit(MAX_ITEMS)
                .map(c -> shorten((c.getOutcome() != null ? c.getOutcome() + ": " : "") + c.getSummary()))
                .toList();
        int openTasks = (int) tasks.findAllByTenantIdAndEntityTypeAndEntityId(tenantId, "LEAD", lead.getId()).stream()
                .filter(t -> t.getStatus() != TaskStatus.DONE && t.getStatus() != TaskStatus.CANCELLED).count();

        var lastNote = leadNotes.stream().map(BaseEntity::getCreatedAt).filter(Objects::nonNull).findFirst()
                .map(t -> t.atZone(ZoneId.systemDefault()).toInstant());
        var lastCall = leadCalls.stream().map(VoiceCall::getEndedAt).filter(Objects::nonNull).max(Comparator.naturalOrder());
        var lastContact = Stream.of(lastNote, lastCall).flatMap(java.util.Optional::stream).max(Comparator.naturalOrder());

        return new LeadFacts(tenantId, lead.getStatus() == null ? null : lead.getStatus().name(), lead.getSource(),
                lead.getInterestLevel(), lead.getAiCallCount(), days(created(lead), now),
                lastContact.map(t -> days(t, now)).orElse(null), openTasks, noteTexts, summaries);
    }

    private static Instant created(Lead lead) {
        LocalDateTime at = lead.getCreatedAt();
        return at == null ? Instant.EPOCH : at.atZone(ZoneId.systemDefault()).toInstant();
    }

    private static long days(Instant from, Instant now) {
        return Math.max(0, Duration.between(from, now).toDays());
    }

    private static String shorten(String text) {
        var t = text.strip().replaceAll("\\s+", " ");
        return t.length() <= MAX_CHARS ? t : t.substring(0, MAX_CHARS - 1) + "…";
    }
}

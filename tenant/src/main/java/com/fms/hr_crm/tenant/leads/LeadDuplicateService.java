package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.response.LeadResponse;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Finds leads that are the same person (same email or phone) and merges two of them: the kept lead takes the other's
 * missing details and notes, and everything linked to the other (clients, notes, tasks, AI calls) moves over.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LeadDuplicateService {

    static final int MAX_GROUPS = 100;
    static final String LEAD = "LEAD";

    private final LeadRepository leads;
    private final RecordAccess recordAccess;
    private final ClientRepository clients;
    private final NoteRepository notes;
    private final TaskRepository tasks;
    private final VoiceCallRepository calls;
    private final TenantAuditRecorder audit;

    public record DuplicateGroup(String reason, List<LeadResponse> leads) {
    }

    /** Groups of two or more visible leads that look like the same person, largest first. */
    @Transactional(readOnly = true)
    public List<DuplicateGroup> find(TenantUser user) {
        var visible = visible(user);
        var parent = new HashMap<UUID, UUID>();
        visible.forEach(l -> parent.put(l.getId(), l.getId()));
        var reasons = new HashMap<UUID, String>();
        link(visible, LeadKeys::email, parent, reasons, "Same email");
        link(visible, LeadKeys::phone, parent, reasons, "Same phone");

        var groups = new LinkedHashMap<UUID, List<Lead>>();
        for (var lead : visible) {
            groups.computeIfAbsent(root(parent, lead.getId()), k -> new ArrayList<>()).add(lead);
        }
        return groups.entrySet().stream()
                .filter(e -> e.getValue().size() > 1)
                .sorted(Comparator.comparingInt((Map.Entry<UUID, List<Lead>> e) -> e.getValue().size()).reversed())
                .limit(MAX_GROUPS)
                .map(e -> new DuplicateGroup(reasons.getOrDefault(e.getKey(), "Same email or phone"),
                        e.getValue().stream().sorted(Comparator.comparing(Lead::getCreatedAt,
                                Comparator.nullsLast(Comparator.naturalOrder()))).map(LeadResponse::from).toList()))
                .toList();
    }

    /** Merges {@code otherId} into {@code keepId} and deletes the other lead. Both must be visible to the person. */
    @Transactional
    public LeadResponse merge(TenantUser user, UUID keepId, UUID otherId) {
        if (keepId.equals(otherId)) {
            throw new IllegalArgumentException("Choose two different leads");
        }
        var tenantId = user.getTenantId();
        var keep = require(user, keepId);
        var other = require(user, otherId);
        if (keep.getLastName() == null) keep.setLastName(other.getLastName());
        if (keep.getEmail() == null) keep.setEmail(other.getEmail());
        if (keep.getPhone() == null) keep.setPhone(other.getPhone());
        if (keep.getSource() == null) keep.setSource(other.getSource());
        if (keep.getAssignedAgentId() == null) keep.setAssignedAgentId(other.getAssignedAgentId());
        if (other.getNotes() != null && !other.getNotes().isBlank()) {
            var merged = "Merged from " + name(other) + ": " + other.getNotes();
            keep.setNotes(keep.getNotes() == null || keep.getNotes().isBlank() ? merged : keep.getNotes() + "\n\n" + merged);
        }

        int moved = 0;
        for (var client : clients.findAllByTenantIdAndLeadId(tenantId, otherId)) {
            client.setLeadId(keepId);
            moved++;
        }
        for (var note : notes.findAllByTenantIdAndEntityTypeAndEntityId(tenantId, LEAD, otherId)) {
            note.setEntityId(keepId);
            moved++;
        }
        for (var task : tasks.findAllByTenantIdAndEntityTypeAndEntityId(tenantId, LEAD, otherId)) {
            task.setEntityId(keepId);
            moved++;
        }
        for (var call : calls.findAllByTenantIdAndLeadId(tenantId, otherId)) {
            call.setLeadId(keepId);
            moved++;
        }
        leads.delete(other);
        var saved = leads.save(keep);
        audit.record(tenantId, "LEADS_MERGED", "Lead " + name(other) + " merged into " + name(keep));
        log.info("Lead {} merged into {} in tenant {} ({} linked records moved)", otherId, keepId, tenantId, moved);
        return LeadResponse.from(saved);
    }

    private Lead require(TenantUser user, UUID id) {
        var lead = leads.findByIdAndTenantId(id, user.getTenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Lead", id));
        if (!recordAccess.canSee(user, lead.getAssignedAgentId())) {
            throw new ResourceNotFoundException("Lead", id);
        }
        return lead;
    }

    private List<Lead> visible(TenantUser user) {
        return recordAccess.visibleAssignees(user)
                .map(ids -> leads.findAllByTenantIdAndAssignedAgentIdIn(user.getTenantId(), ids))
                .orElseGet(() -> leads.findAllByTenantId(user.getTenantId()));
    }

    private static void link(List<Lead> leads, java.util.function.Function<Lead, String> key, Map<UUID, UUID> parent,
                             Map<UUID, String> reasons, String reason) {
        var first = new HashMap<String, UUID>();
        for (var lead : leads) {
            var k = key.apply(lead);
            if (k == null) continue;
            var seen = first.putIfAbsent(k, lead.getId());
            if (seen != null) {
                var a = root(parent, seen);
                var b = root(parent, lead.getId());
                if (!a.equals(b)) {
                    parent.put(b, a);
                    var r = reasons.containsKey(a) || reasons.containsKey(b) ? "Same email or phone" : reason;
                    reasons.put(a, reasons.containsKey(a) && reasons.get(a).equals(reason) ? reason : r);
                }
            }
        }
    }

    private static UUID root(Map<UUID, UUID> parent, UUID id) {
        var r = id;
        while (!parent.get(r).equals(r)) {
            r = parent.get(r);
        }
        return r;
    }

    private static String name(Lead lead) {
        return (lead.getFirstName() + " " + (lead.getLastName() == null ? "" : lead.getLastName())).strip();
    }
}

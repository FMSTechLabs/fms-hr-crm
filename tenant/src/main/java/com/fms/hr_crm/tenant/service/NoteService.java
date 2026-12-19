package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateNoteRequest;
import com.fms.hr_crm.tenant.model.dto.response.NoteResponse;
import com.fms.hr_crm.tenant.model.entity.Note;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.timeline.RecordType;
import com.fms.hr_crm.tenant.timeline.RecordVisibility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Notes on leads, clients and properties. A person reads and adds notes only on records they may see; a note can be
 * deleted by its author or by someone who may delete leads. Adding or deleting also needs the right to change that
 * kind of record.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NoteService {

    static final int MAX_LENGTH = 10_000;

    private final NoteRepository noteRepository;
    private final RecordVisibility visibility;

    /** Newest first. */
    @Transactional(readOnly = true)
    public List<NoteResponse> listNotes(TenantUser user, String entityType, UUID entityId) {
        var type = RecordType.parse(entityType);
        visibility.require(user, type, entityId);
        log.debug("Listing notes for tenant {}, entity {}/{}", user.getTenantId(), type, entityId);
        return noteRepository.findAllByTenantIdAndEntityTypeAndEntityId(user.getTenantId(), type.name(), entityId).stream()
                .sorted(Comparator.comparing(Note::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(NoteResponse::from)
                .toList();
    }

    @Transactional
    public NoteResponse createNote(TenantUser user, CreateNoteRequest request) {
        var type = RecordType.parse(request.entityType());
        visibility.require(user, type, request.entityId());
        requireChange(user, type);
        var content = request.content().strip();
        if (content.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("A note can be at most " + MAX_LENGTH + " characters");
        }
        var note = Note.builder()
                .tenantId(user.getTenantId())
                .entityType(type.name())
                .entityId(request.entityId())
                .content(content)
                .authorId(user.getUserId())
                .build();
        log.info("Note added to {} {} in tenant {}", type, request.entityId(), user.getTenantId());
        return NoteResponse.from(noteRepository.save(note));
    }

    @Transactional
    public void deleteNote(TenantUser user, UUID noteId) {
        var note = noteRepository.findByIdAndTenantId(noteId, user.getTenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Note", noteId));
        var type = RecordType.parse(note.getEntityType());
        visibility.require(user, type, note.getEntityId());
        requireChange(user, type);
        if (!note.getAuthorId().equals(user.getUserId()) && !user.can(Permission.LEADS_DELETE)) {
            throw new AccessDeniedException("Only the author can delete this note");
        }
        noteRepository.delete(note);
        log.info("Note {} deleted in tenant {}", noteId, user.getTenantId());
    }

    private static void requireChange(TenantUser user, RecordType type) {
        if (!user.can(type.change())) {
            throw new AccessDeniedException("Needs " + type.change());
        }
    }
}

package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateNoteRequest;
import com.fms.hr_crm.tenant.model.dto.response.NoteResponse;
import com.fms.hr_crm.tenant.model.entity.Note;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class NoteService {

    private final NoteRepository noteRepository;

    public List<NoteResponse> listNotes(UUID tenantId, String entityType, UUID entityId) {
        log.debug("Listing notes for tenant {}, entity {}/{}", tenantId, entityType, entityId);
        return noteRepository.findAllByTenantIdAndEntityTypeAndEntityId(tenantId, entityType, entityId).stream()
                .map(NoteResponse::from)
                .toList();
    }

    @Transactional
    public NoteResponse createNote(UUID tenantId, UUID authorId, CreateNoteRequest request) {
        log.info("Creating note for tenant {}, author {}", tenantId, authorId);
        var note = Note.builder()
                .tenantId(tenantId)
                .entityType(request.entityType())
                .entityId(request.entityId())
                .content(request.content())
                .authorId(authorId)
                .build();
        return NoteResponse.from(noteRepository.save(note));
    }

    @Transactional
    public void deleteNote(UUID tenantId, UUID noteId) {
        log.info("Deleting note {} for tenant {}", noteId, tenantId);
        var note = noteRepository.findByIdAndTenantId(noteId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Note", noteId));
        noteRepository.delete(note);
    }
}

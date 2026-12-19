package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.dto.request.CreateNoteRequest;
import com.fms.hr_crm.tenant.model.entity.Note;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.timeline.RecordType;
import com.fms.hr_crm.tenant.timeline.RecordVisibility;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NoteServiceTest {

    private final NoteRepository notes = mock(NoteRepository.class);
    private final RecordVisibility visibility = mock(RecordVisibility.class);
    private final NoteService service = new NoteService(notes, visibility);
    private final UUID tenant = UUID.randomUUID();

    private TenantUser user(Permission... permissions) {
        var set = EnumSet.noneOf(Permission.class);
        set.addAll(List.of(permissions));
        return new TenantUser(UUID.randomUUID(), "u@x.local", "SALES_AGENT", tenant, "TENANT",
                new TenantAccess(set, DataScope.ALL, null, null));
    }

    private Note note(UUID author, int hoursAgo) {
        var n = Note.builder().tenantId(tenant).entityType("CLIENT").entityId(UUID.randomUUID()).content("c")
                .authorId(author).build();
        n.setId(UUID.randomUUID());
        n.setCreatedAt(LocalDateTime.now().minusHours(hoursAgo));
        return n;
    }

    @Test
    void listsNotesNewestFirstAfterCheckingTheRecord() {
        var id = UUID.randomUUID();
        var older = note(null, 5);
        var newer = note(null, 1);
        when(notes.findAllByTenantIdAndEntityTypeAndEntityId(tenant, "LEAD", id)).thenReturn(List.of(older, newer));
        var viewer = user(Permission.LEADS_VIEW);
        assertThat(service.listNotes(viewer, "lead", id)).extracting(n -> n.id()).containsExactly(newer.getId(), older.getId());
        verify(visibility).require(viewer, RecordType.LEAD, id);
    }

    @Test
    void addingANoteNeedsTheRightToChangeThatRecordType() {
        var id = UUID.randomUUID();
        when(notes.save(any())).thenAnswer(i -> i.getArgument(0));
        var viewer = user(Permission.CLIENTS_VIEW);
        assertThatThrownBy(() -> service.createNote(viewer, new CreateNoteRequest("CLIENT", id, "hi")))
                .isInstanceOf(AccessDeniedException.class);

        var agent = user(Permission.CLIENTS_VIEW, Permission.CLIENTS_MANAGE);
        var saved = service.createNote(agent, new CreateNoteRequest("client", id, "  met today  "));
        assertThat(saved.entityType()).isEqualTo("CLIENT");
        assertThat(saved.content()).isEqualTo("met today");
        assertThat(saved.authorId()).isEqualTo(agent.getUserId());
        assertThatThrownBy(() -> service.createNote(agent, new CreateNoteRequest("CLIENT", id, "x".repeat(NoteService.MAX_LENGTH + 1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.createNote(agent, new CreateNoteRequest("DEAL", id, "x")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyTheAuthorOrSomeoneWhoMayDeleteLeadsRemovesANote() {
        var author = user(Permission.CLIENTS_MANAGE);
        var colleague = user(Permission.CLIENTS_MANAGE);
        var manager = user(Permission.CLIENTS_MANAGE, Permission.LEADS_DELETE);
        var mine = note(author.getUserId(), 1);
        when(notes.findByIdAndTenantId(mine.getId(), tenant)).thenReturn(Optional.of(mine));

        assertThatThrownBy(() -> service.deleteNote(colleague, mine.getId())).isInstanceOf(AccessDeniedException.class);
        service.deleteNote(manager, mine.getId());
        service.deleteNote(author, mine.getId());
        verify(notes, times(2)).delete(mine);
        assertThatThrownBy(() -> service.deleteNote(author, UUID.randomUUID()))
                .isInstanceOf(com.fms.hr_crm.tenant.exception.ResourceNotFoundException.class);
    }
}

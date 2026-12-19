package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.entity.Client;
import com.fms.hr_crm.tenant.model.entity.Note;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.TENANT;
import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.lead;
import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class LeadDuplicateServiceTest {

    private final LeadRepository leads = mock(LeadRepository.class);
    private final ClientRepository clients = mock(ClientRepository.class);
    private final NoteRepository notes = mock(NoteRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final VoiceCallRepository calls = mock(VoiceCallRepository.class);
    private final TenantAuditRecorder audit = mock(TenantAuditRecorder.class);
    private final LeadDuplicateService service = new LeadDuplicateService(leads,
            new RecordAccess(mock(TenantUserRepository.class)), clients, notes, tasks, calls, audit);

    @Test
    void groupsLeadsSharingAnEmailOrPhone() {
        var a = lead("A", "a@x.com", null, null, 3);
        var b = lead("B", "A@X.com", "9876543210", null, 2);
        var c = lead("C", null, "+91 98765 43210", null, 1);
        var d = lead("D", "d@x.com", "1112223334", null, 1);
        var e = lead("E", "e@x.com", null, null, 1);
        var f = lead("F", "e@x.com", null, null, 2);
        when(leads.findAllByTenantId(TENANT)).thenReturn(List.of(a, b, c, d, e, f));

        var groups = service.find(user(DataScope.ALL));

        assertThat(groups).hasSize(2);
        assertThat(groups.get(0).leads()).extracting(r -> r.firstName()).containsExactly("A", "B", "C");
        assertThat(groups.get(0).reason()).isEqualTo("Same email or phone");
        assertThat(groups.get(1).leads()).extracting(r -> r.firstName()).containsExactly("F", "E");
        assertThat(groups.get(1).reason()).isEqualTo("Same email");
    }

    @Test
    void mergeFillsGapsMovesLinkedRecordsAndDeletesTheOther() {
        var keep = lead("Asha", null, "9876543210", null, 3);
        keep.setNotes("first");
        var other = lead("Asha", "asha@x.com", null, UUID.randomUUID(), 1);
        other.setLastName("K");
        other.setNotes("second");
        when(leads.findByIdAndTenantId(keep.getId(), TENANT)).thenReturn(Optional.of(keep));
        when(leads.findByIdAndTenantId(other.getId(), TENANT)).thenReturn(Optional.of(other));
        when(leads.save(any())).thenAnswer(i -> i.getArgument(0));
        var client = new Client();
        var note = new Note();
        var task = new Task();
        var call = new VoiceCall();
        when(clients.findAllByTenantIdAndLeadId(TENANT, other.getId())).thenReturn(List.of(client));
        when(notes.findAllByTenantIdAndEntityTypeAndEntityId(TENANT, "LEAD", other.getId())).thenReturn(List.of(note));
        when(tasks.findAllByTenantIdAndEntityTypeAndEntityId(TENANT, "LEAD", other.getId())).thenReturn(List.of(task));
        when(calls.findAllByTenantIdAndLeadId(TENANT, other.getId())).thenReturn(List.of(call));

        var merged = service.merge(user(DataScope.ALL), keep.getId(), other.getId());

        assertThat(merged.email()).isEqualTo("asha@x.com");
        assertThat(merged.lastName()).isEqualTo("K");
        assertThat(merged.phone()).isEqualTo("9876543210");
        assertThat(merged.assignedAgentId()).isEqualTo(other.getAssignedAgentId());
        assertThat(keep.getNotes()).isEqualTo("first\n\nMerged from Asha K: second");
        assertThat(client.getLeadId()).isEqualTo(keep.getId());
        assertThat(note.getEntityId()).isEqualTo(keep.getId());
        assertThat(task.getEntityId()).isEqualTo(keep.getId());
        assertThat(call.getLeadId()).isEqualTo(keep.getId());
        verify(leads).delete(other);
        verify(audit).record(eq(TENANT), eq("LEADS_MERGED"), anyString());
    }

    @Test
    void mergeNeedsTwoLeadsTheCallerCanSee() {
        var agent = user(DataScope.OWN);
        var mine = lead("M", null, null, agent.getUserId(), 1);
        var notMine = lead("N", null, null, UUID.randomUUID(), 1);
        when(leads.findByIdAndTenantId(mine.getId(), TENANT)).thenReturn(Optional.of(mine));
        when(leads.findByIdAndTenantId(notMine.getId(), TENANT)).thenReturn(Optional.of(notMine));

        assertThatThrownBy(() -> service.merge(agent, mine.getId(), mine.getId())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.merge(agent, mine.getId(), notMine.getId())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.merge(agent, mine.getId(), UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
        verify(leads, never()).delete(any());
    }
}

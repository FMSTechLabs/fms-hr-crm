package com.fms.hr_crm.tenant.ai;

import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.entity.Note;
import com.fms.hr_crm.tenant.model.entity.Task;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import com.fms.hr_crm.tenant.repository.NoteRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LeadFactsBuilderTest {

    private final NoteRepository notes = mock(NoteRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final VoiceCallRepository calls = mock(VoiceCallRepository.class);
    private final Instant now = Instant.parse("2026-12-19T10:00:00Z");
    private final LeadFactsBuilder builder = new LeadFactsBuilder(notes, tasks, calls, Clock.fixed(now, ZoneOffset.UTC));

    private Note note(String text, int daysAgo) {
        var n = Note.builder().content(text).build();
        ReflectionTestUtils.setField(n, "createdAt", LocalDateTime.ofInstant(now.minusSeconds(daysAgo * 86400L), ZoneId.systemDefault()));
        return n;
    }

    @Test
    void factsLeaveOutContactDetailsAndKeepTheLatestSignals() {
        var tenant = UUID.randomUUID();
        var lead = Lead.builder().id(UUID.randomUUID()).tenantId(tenant).firstName("Priya").phone("+919876543210")
                .email("p@x.in").status(LeadStatus.CONTACTED).source("Website").interestLevel("WARM").aiCallCount(2)
                .notes("From the expo stand   ").build();
        ReflectionTestUtils.setField(lead, "createdAt", LocalDateTime.ofInstant(now.minusSeconds(10 * 86400L), ZoneId.systemDefault()));
        when(notes.findAllByTenantIdAndEntityTypeAndEntityId(tenant, "LEAD", lead.getId()))
                .thenReturn(List.of(note("Older note", 6), note("Wants 2BHK " + "x".repeat(500), 2)));
        when(calls.findTop20ByTenantIdAndLeadIdOrderByCreatedAtDesc(tenant, lead.getId())).thenReturn(List.of(
                VoiceCall.builder().outcome("CALLBACK_REQUESTED").summary("Call back Saturday").endedAt(now.minusSeconds(86400)).build(),
                VoiceCall.builder().endedAt(now.minusSeconds(3 * 86400)).build()));
        when(tasks.findAllByTenantIdAndEntityTypeAndEntityId(tenant, "LEAD", lead.getId())).thenReturn(List.of(
                Task.builder().status(TaskStatus.TODO).build(), Task.builder().status(TaskStatus.DONE).build()));

        var f = builder.build(lead);

        assertThat(f.status()).isEqualTo("CONTACTED");
        assertThat(f.daysSinceCreated()).isEqualTo(10);
        assertThat(f.daysSinceContact()).isEqualTo(1);
        assertThat(f.openTasks()).isEqualTo(1);
        assertThat(f.notes()).hasSize(3);
        assertThat(f.notes().get(0)).startsWith("Wants 2BHK").hasSize(400);
        assertThat(f.notes().get(2)).isEqualTo("From the expo stand");
        assertThat(f.callSummaries()).containsExactly("CALLBACK_REQUESTED: Call back Saturday");
        assertThat(f.toString()).doesNotContain("Priya", "9876543210", "p@x.in");
    }

    @Test
    void aNewLeadWithNothingYetHasNoContact() {
        var lead = Lead.builder().id(UUID.randomUUID()).tenantId(UUID.randomUUID()).firstName("A").build();
        var f = builder.build(lead);
        assertThat(f.daysSinceContact()).isNull();
        assertThat(f.notes()).isEmpty();
        assertThat(f.callSummaries()).isEmpty();
    }
}

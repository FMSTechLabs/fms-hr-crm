package com.fms.hr_crm.tenant.voice.compliance;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCallTranscript;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallTranscriptRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RetentionServiceTest {

    private final CallingRulesRepository rules = mock(CallingRulesRepository.class);
    private final VoiceCallRepository calls = mock(VoiceCallRepository.class);
    private final VoiceCallTranscriptRepository transcripts = mock(VoiceCallTranscriptRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T00:00:00Z"), ZoneOffset.UTC);
    private final RetentionService service = new RetentionService(rules, calls, transcripts, clock);
    private final UUID tenant = UUID.randomUUID();

    @Test
    void oldRecordingLinksAndTranscriptsAreRemovedButCallsStay() {
        when(rules.findByTenantId(tenant)).thenReturn(Optional.of(CallingRules.builder().tenantId(tenant)
                .recordingRetentionDays(30).transcriptRetentionDays(10).build()));
        var call = VoiceCall.builder().id(UUID.randomUUID()).recordingUrl("https://rec").build();
        when(calls.findAllByTenantIdAndEndedAtBeforeAndRecordingUrlIsNotNull(tenant, Instant.parse("2026-11-19T00:00:00Z")))
                .thenReturn(List.of(call));
        var transcript = new VoiceCallTranscript();
        when(transcripts.findAllEndedBefore(tenant, Instant.parse("2026-12-09T00:00:00Z"))).thenReturn(List.of(transcript));

        var purged = service.purge(tenant);

        assertThat(purged).isEqualTo(new RetentionService.Purged(1, 1));
        assertThat(call.getRecordingUrl()).isNull();
        verify(calls).save(call);
        verify(transcripts).deleteAll(List.of(transcript));
        verify(calls, never()).delete(org.mockito.ArgumentMatchers.<VoiceCall>any());
    }

    @Test
    void withoutRulesNothingIsRemoved() {
        when(rules.findByTenantId(tenant)).thenReturn(Optional.empty());
        assertThat(service.purge(tenant)).isEqualTo(new RetentionService.Purged(0, 0));
        when(rules.findByTenantId(tenant)).thenReturn(Optional.of(CallingRules.builder().build()));
        assertThat(service.purge(tenant)).isEqualTo(new RetentionService.Purged(0, 0));
        verifyNoInteractions(calls, transcripts);
    }

    private static <T> T any() {
        return org.mockito.ArgumentMatchers.any();
    }
}

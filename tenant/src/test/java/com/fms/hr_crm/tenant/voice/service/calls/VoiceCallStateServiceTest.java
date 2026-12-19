package com.fms.hr_crm.tenant.voice.service.calls;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCallTranscript;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallEventSource;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.model.CallUsage;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot;
import com.fms.hr_crm.tenant.voice.provider.model.TranscriptSegment;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallEventRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallTranscriptRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceCostConfigurationService;
import com.fms.hr_crm.tenant.voice.service.cost.VoiceCostCalculator;
import com.fms.hr_crm.tenant.voice.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VoiceCallStateServiceTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    private VoiceCallRepository callRepository;
    private VoiceCallEventRepository eventRepository;
    private VoiceCallTranscriptRepository transcriptRepository;
    private VoiceCallStateService service;
    private VoiceCall call;

    private com.fms.hr_crm.tenant.voice.outcome.CallOutcomeService outcomes;

    @BeforeEach
    void setUp() {
        callRepository = mock(VoiceCallRepository.class);
        eventRepository = mock(VoiceCallEventRepository.class);
        outcomes = mock(com.fms.hr_crm.tenant.voice.outcome.CallOutcomeService.class);
        transcriptRepository = mock(VoiceCallTranscriptRepository.class);
        var costs = mock(VoiceCostConfigurationService.class);
        when(costs.findEffective(any(), any(), any())).thenReturn(Optional.empty());
        service = new VoiceCallStateService(callRepository, eventRepository, transcriptRepository, costs,
                new VoiceCostCalculator(), new ObjectMapper(), clock, outcomes);
        call = VoiceCall.builder().id(UUID.randomUUID()).tenantId(UUID.randomUUID()).providerConfigId(UUID.randomUUID())
                .providerType(ProviderType.MOCK).status(VoiceCallStatus.DIALING).build();
        when(callRepository.findById(call.getId())).thenReturn(Optional.of(call));
        when(transcriptRepository.findByCallId(call.getId())).thenReturn(Optional.empty());
    }

    private static ProviderCallSnapshot snapshot(NormalizedCallStatus status, List<TranscriptSegment> transcript, int seconds) {
        return new ProviderCallSnapshot("p-1", status, null, null, null, new CallUsage(seconds, seconds, null, null),
                null, transcript, null, Map.of("classification", "WARM"), null, null);
    }

    @Test
    void statusOnlyMovesForward() {
        assertThat(service.applySnapshot(call.getId(), snapshot(NormalizedCallStatus.COMPLETED, List.of(), 90), VoiceCallEventSource.WEBHOOK)).isTrue();
        assertThat(call.getStatus()).isEqualTo(VoiceCallStatus.COMPLETED);
        assertThat(call.getEndedAt()).isEqualTo(clock.instant());
        assertThat(call.getOutcome()).isEqualTo("WARM");

        service.applySnapshot(call.getId(), snapshot(NormalizedCallStatus.RINGING, List.of(), 0), VoiceCallEventSource.WEBHOOK);
        assertThat(call.getStatus()).isEqualTo(VoiceCallStatus.COMPLETED);
        assertThat(call.getDurationSec()).isEqualTo(90);
    }

    @Test
    void sameSnapshotTwiceChangesNothing() {
        var s = snapshot(NormalizedCallStatus.IN_PROGRESS, List.of(new TranscriptSegment(TranscriptSegment.Speaker.AGENT, "Hi", null)), 10);
        assertThat(service.applySnapshot(call.getId(), s, VoiceCallEventSource.WEBHOOK)).isTrue();
        when(transcriptRepository.findByCallId(call.getId())).thenReturn(Optional.of(new VoiceCallTranscript()));
        assertThat(service.applySnapshot(call.getId(), s, VoiceCallEventSource.POLL)).isFalse();
        verify(transcriptRepository, times(1)).save(any());
        assertThat(call.getAnsweredAt()).isEqualTo(clock.instant());
    }

    @Test
    void markDialedStoresProviderId() {
        call.setStatus(VoiceCallStatus.QUEUED);
        service.markDialed(call.getId(), "exec-9");
        assertThat(call.getProviderCallId()).isEqualTo("exec-9");
        assertThat(call.getStatus()).isEqualTo(VoiceCallStatus.DIALING);
    }

    @Test
    void finishIgnoresAlreadyFinishedCalls() {
        assertThat(service.finish(call.getId(), VoiceCallStatus.FAILED, "X", "detail")).isTrue();
        assertThat(service.finish(call.getId(), VoiceCallStatus.CANCELLED, "Y", "detail")).isFalse();
        assertThat(call.getErrorCode()).isEqualTo("X");
        assertThatThrownBy(() -> service.finish(call.getId(), VoiceCallStatus.RINGING, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void recordEventSavesTimelineEntry() {
        service.recordEvent(call, "STATUS_CHANGED", VoiceCallStatus.QUEUED, VoiceCallEventSource.CRM, "x");
        verify(eventRepository).save(any());
    }

    @Test
    void analysisIsStoredAndFinishedCallsAreHandedToTheOutcomes() {
        var snapshot = new com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot("p1",
                com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus.COMPLETED, null, null, null, null, null,
                null, null, java.util.Map.of("classification", "WARM", "budget", "8000000"), null, null);
        service.applySnapshot(call.getId(), snapshot, VoiceCallEventSource.WEBHOOK);
        org.assertj.core.api.Assertions.assertThat(call.getAnalysisJson()).isEqualTo("{\"budget\":\"8000000\",\"classification\":\"WARM\"}");
        org.mockito.Mockito.verify(outcomes).process(call);
        org.mockito.Mockito.clearInvocations(outcomes);
        service.applySnapshot(call.getId(), snapshot, VoiceCallEventSource.WEBHOOK);
        org.mockito.Mockito.verifyNoInteractions(outcomes); // nothing new
    }
}

package com.fms.hr_crm.tenant.voice.provider.mock;

import com.fms.hr_crm.tenant.voice.provider.model.CallUsage;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallEvent;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedEventType;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot;
import com.fms.hr_crm.tenant.voice.provider.model.TranscriptSegment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Builds the deterministic event timeline of a sandbox call, the same shape a real provider would send:
 * ringing → answered → completed → transcript → recording → analysis → usage (or a failure status).
 */
class MockCallSimulator {

    static final String CURRENCY = "INR";
    /** Fake sandbox rate; real rates come from cost configuration, never from code. */
    static final BigDecimal MOCK_RATE_PER_MINUTE = new BigDecimal("5.00");

    private static final int RING_AT = 2;
    private static final int ANSWER_AT = 6;
    private static final int NO_ANSWER_AFTER = 32;

    List<NormalizedCallEvent> timeline(String callId, String correlationId, MockScenario scenario, Instant start) {
        var events = new ArrayList<NormalizedCallEvent>();
        var b = new Builder(callId, correlationId, start, events);

        switch (scenario) {
            case INVALID_NUMBER -> b.status(1, NormalizedCallStatus.INVALID_NUMBER, null, "Number is not reachable or does not exist");
            case FAILED -> b.status(1, NormalizedCallStatus.FAILED, "MOCK_PROVIDER_ERROR", "Simulated provider failure");
            case BUSY -> {
                b.status(RING_AT, NormalizedCallStatus.RINGING, null, null);
                b.status(RING_AT + 3, NormalizedCallStatus.BUSY, null, null);
            }
            case NO_ANSWER -> {
                b.status(RING_AT, NormalizedCallStatus.RINGING, null, null);
                b.status(NO_ANSWER_AFTER, NormalizedCallStatus.NO_ANSWER, null, null);
            }
            default -> answered(b, scenario);
        }
        return events;
    }

    private void answered(Builder b, MockScenario scenario) {
        int end = ANSWER_AT + scenario.talkSeconds();
        b.status(RING_AT, NormalizedCallStatus.RINGING, null, null);
        b.answeredAt = b.start.plusSeconds(ANSWER_AT);
        b.status(ANSWER_AT, NormalizedCallStatus.IN_PROGRESS, null, null);
        b.endedAt = b.start.plusSeconds(end);
        b.usage = new CallUsage(scenario.talkSeconds(), scenario.talkSeconds(), null, null);
        b.status(end, NormalizedCallStatus.COMPLETED, null, null);

        b.transcript = MockConversationScripts.transcript(scenario);
        b.emit(end + 8, NormalizedEventType.TRANSCRIPT_READY, NormalizedCallStatus.COMPLETED);
        b.recordingUrl = "https://sandbox.invalid/recordings/" + b.callId + ".mp3";
        b.emit(end + 9, NormalizedEventType.RECORDING_READY, NormalizedCallStatus.COMPLETED);
        b.summary = MockConversationScripts.summary(scenario);
        b.analysis = MockConversationScripts.analysis(scenario);
        b.emit(end + 10, NormalizedEventType.ANALYSIS_READY, NormalizedCallStatus.COMPLETED);
        int billableMinutes = (scenario.talkSeconds() + 59) / 60;
        b.usage = new CallUsage(scenario.talkSeconds(), billableMinutes * 60,
                MOCK_RATE_PER_MINUTE.multiply(BigDecimal.valueOf(billableMinutes)), CURRENCY);
        b.emit(end + 11, NormalizedEventType.USAGE_REPORTED, NormalizedCallStatus.COMPLETED);
    }

    /** Accumulates call state so each event carries the snapshot as it was at that moment. */
    private static final class Builder {
        private final String callId;
        private final String correlationId;
        private final Instant start;
        private final List<NormalizedCallEvent> events;
        private Instant answeredAt;
        private Instant endedAt;
        private CallUsage usage = CallUsage.none();
        private String recordingUrl;
        private List<TranscriptSegment> transcript = List.of();
        private String summary;
        private Map<String, String> analysis = Map.of();
        private String errorCode;
        private String errorMessage;

        Builder(String callId, String correlationId, Instant start, List<NormalizedCallEvent> events) {
            this.callId = callId;
            this.correlationId = correlationId;
            this.start = start;
            this.events = events;
        }

        void status(int atSecond, NormalizedCallStatus status, String code, String message) {
            if (status.isTerminal() && endedAt == null) {
                endedAt = start.plusSeconds(atSecond);
            }
            errorCode = code;
            errorMessage = message;
            emit(atSecond, NormalizedEventType.STATUS_CHANGED, status);
        }

        void emit(int atSecond, NormalizedEventType type, NormalizedCallStatus status) {
            var snapshot = new ProviderCallSnapshot(callId, status, start, answeredAt, endedAt, usage, recordingUrl,
                    transcript, summary, analysis, errorCode, errorMessage);
            var dedupKey = callId + ":" + events.size() + ":" + type + ":" + status;
            events.add(new NormalizedCallEvent(dedupKey, callId, correlationId, type,
                    start.plusSeconds(atSecond), snapshot));
        }
    }
}

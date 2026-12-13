package com.fms.hr_crm.tenant.voice.provider.bolna;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus;
import com.fms.hr_crm.tenant.voice.provider.model.TranscriptSegment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BolnaExecutionMapperTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @ParameterizedTest
    @CsvSource({
            "queued,QUEUED", "scheduled,QUEUED", "rescheduled,QUEUED", "initiated,RINGING", "ringing,RINGING",
            "in-progress,IN_PROGRESS", "call-disconnected,IN_PROGRESS", "completed,COMPLETED", "busy,BUSY",
            "no-answer,NO_ANSWER", "canceled,CANCELLED", "stopped,CANCELLED", "failed,FAILED", "error,FAILED",
            "balance-low,FAILED", "something-new,UNKNOWN"})
    void mapsDocumentedStatuses(String bolna, NormalizedCallStatus expected) {
        assertThat(BolnaExecutionMapper.mapStatus(bolna, null)).isEqualTo(expected);
    }

    @Test
    void invalidNumberTerminationWins() {
        assertThat(BolnaExecutionMapper.mapStatus("failed", "invalid_number")).isEqualTo(NormalizedCallStatus.INVALID_NUMBER);
    }

    @Test
    void parsesMultiLineTranscript() {
        var segments = BolnaExecutionMapper.parseTranscript("assistant: Namaste, main Priya bol rahi hoon.\nuser: Haan boliye\ncontinued line\nassistant: Dhanyavaad");
        assertThat(segments).extracting(TranscriptSegment::speaker).containsExactly(
                TranscriptSegment.Speaker.AGENT, TranscriptSegment.Speaker.CUSTOMER, TranscriptSegment.Speaker.AGENT);
        assertThat(segments.get(1).text()).isEqualTo("Haan boliye continued line");
    }

    @Test
    void mapsCompletedExecution() throws Exception {
        var json = mapper.readTree("""
                {"id":"exec-1","status":"completed","conversation_duration":64.6,"total_cost":250,
                 "created_at":"2026-12-12T10:00:00Z","updated_at":"2026-12-12T10:01:20Z",
                 "transcript":"assistant: Hello\\nuser: Hi","summary":"Interested in 2BHK",
                 "extracted_data":{"budget":"80L","visit":true},
                 "telephony_data":{"duration":"70","recording_url":"https://rec.example/1.mp3","hangup_by":"user"}}
                """);
        var snapshot = BolnaExecutionMapper.toSnapshot(json, Map.of());
        assertThat(snapshot.status()).isEqualTo(NormalizedCallStatus.COMPLETED);
        assertThat(snapshot.usage().durationSeconds()).isEqualTo(65);
        assertThat(snapshot.usage().billableSeconds()).isEqualTo(70);
        assertThat(snapshot.usage().providerCost()).as("cost unit not configured").isNull();
        assertThat(snapshot.endedAt()).isEqualTo(Instant.parse("2026-12-12T10:01:20Z"));
        assertThat(snapshot.answeredAt()).isEqualTo(Instant.parse("2026-12-12T10:00:15Z"));
        assertThat(snapshot.recordingUrl()).isEqualTo("https://rec.example/1.mp3");
        assertThat(snapshot.transcript()).hasSize(2);
        assertThat(snapshot.analysis()).containsEntry("budget", "80L").containsEntry("visit", "true").containsEntry("hangup_by", "user");
        assertThat(snapshot.errorCode()).isNull();

        var withCost = BolnaExecutionMapper.toSnapshot(json, Map.of("reported_cost_unit", "CENTS", "reported_cost_currency", "USD"));
        assertThat(withCost.usage().providerCost()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(withCost.usage().currency()).isEqualTo("USD");
    }

    @Test
    void failedExecutionCarriesMaskedError() throws Exception {
        var json = mapper.readTree("""
                {"id":"exec-2","status":"failed","termination_reason":"insufficient_balance",
                 "error_message":"could not dial +919876543210","updated_at":"2026-12-12T10:00:05"}
                """);
        var snapshot = BolnaExecutionMapper.toSnapshot(json, Map.of());
        assertThat(snapshot.status()).isEqualTo(NormalizedCallStatus.FAILED);
        assertThat(snapshot.errorCode()).isEqualTo("insufficient_balance");
        assertThat(snapshot.errorMessage()).doesNotContain("9876543210");
        assertThat(snapshot.endedAt()).isEqualTo(Instant.parse("2026-12-12T10:00:05Z"));
    }
}

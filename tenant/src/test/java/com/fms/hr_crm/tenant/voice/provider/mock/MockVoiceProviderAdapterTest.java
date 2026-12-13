package com.fms.hr_crm.tenant.voice.provider.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.voice.provider.ProviderErrorKind;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.model.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MockVoiceProviderAdapterTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    private final MockVoiceProviderAdapter adapter = new MockVoiceProviderAdapter(clock, new ObjectMapper().findAndRegisterModules());
    private final ProviderContext ctx = new ProviderContext(UUID.randomUUID(), UUID.randomUUID(), null, null,
            "webhook-secret", null, null, Map.of(), Duration.ofSeconds(1), Duration.ofSeconds(1));

    private OutboundCallRequest request(String number, String idempotencyKey) {
        return new OutboundCallRequest("crm-call-1", idempotencyKey, number, VoiceLanguage.HINGLISH, Map.of(), 300);
    }

    @ParameterizedTest
    @CsvSource({
            "+919000000001, COMPLETED",
            "+919000000002, COMPLETED",
            "+919000000006, NO_ANSWER",
            "+919000000007, BUSY",
            "+919000000008, INVALID_NUMBER",
            "+919000000009, FAILED"
    })
    void lastDigitSelectsScenarioOutcome(String number, NormalizedCallStatus expected) {
        var result = adapter.initiateCall(ctx, request(number, null));
        assertThat(result.status()).isEqualTo(NormalizedCallStatus.QUEUED);

        clock.advance(Duration.ofMinutes(10));
        var snapshot = adapter.getCall(ctx, result.providerCallId());
        assertThat(snapshot.status()).isEqualTo(expected);
        assertThat(snapshot.status().isTerminal()).isTrue();
    }

    @Test
    void hotCallProgressesThroughLifecycleWithTranscriptAnalysisAndUsage() {
        var id = adapter.initiateCall(ctx, request("+919000000001", null)).providerCallId();
        assertThat(adapter.getCall(ctx, id).status()).isEqualTo(NormalizedCallStatus.QUEUED);

        clock.advance(Duration.ofSeconds(3));
        assertThat(adapter.getCall(ctx, id).status()).isEqualTo(NormalizedCallStatus.RINGING);

        clock.advance(Duration.ofSeconds(5));
        var inProgress = adapter.getCall(ctx, id);
        assertThat(inProgress.status()).isEqualTo(NormalizedCallStatus.IN_PROGRESS);
        assertThat(inProgress.answeredAt()).isNotNull();

        clock.advance(Duration.ofMinutes(5));
        var done = adapter.getCall(ctx, id);
        assertThat(done.status()).isEqualTo(NormalizedCallStatus.COMPLETED);
        assertThat(done.transcript()).isNotEmpty();
        assertThat(done.recordingUrl()).startsWith("https://sandbox.invalid/");
        assertThat(done.analysis()).containsEntry("classification", "HOT");
        assertThat(done.usage().durationSeconds()).isEqualTo(185);
        assertThat(done.usage().billableSeconds()).isEqualTo(240);
        assertThat(done.usage().providerCost()).isEqualByComparingTo("20.00");
    }

    @Test
    void scenarioVariableOverridesLastDigit() {
        var req = new OutboundCallRequest("c", null, "+919000000001", VoiceLanguage.HINDI,
                Map.of(MockScenario.VARIABLE, "not_interested"), 300);
        var id = adapter.initiateCall(ctx, req).providerCallId();
        clock.advance(Duration.ofMinutes(5));
        assertThat(adapter.getCall(ctx, id).analysis())
                .containsEntry("classification", "NOT_INTERESTED")
                .containsEntry("opted_out", "true");
    }

    @Test
    void sameIdempotencyKeyDoesNotPlaceASecondCall() {
        var first = adapter.initiateCall(ctx, request("+919000000001", "key-1"));
        var second = adapter.initiateCall(ctx, request("+919000000001", "key-1"));
        var other = adapter.initiateCall(ctx, request("+919000000001", "key-2"));
        assertThat(second.providerCallId()).isEqualTo(first.providerCallId());
        assertThat(other.providerCallId()).isNotEqualTo(first.providerCallId());
    }

    @Test
    void rejectsNonE164Numbers() {
        assertThatThrownBy(() -> adapter.initiateCall(ctx, request("09876543210", null)))
                .isInstanceOfSatisfying(ProviderException.class,
                        e -> assertThat(e.getKind()).isEqualTo(ProviderErrorKind.BAD_REQUEST));
    }

    @Test
    void terminateBeforeCompletionCancelsTheCall() {
        var id = adapter.initiateCall(ctx, request("+919000000001", null)).providerCallId();
        clock.advance(Duration.ofSeconds(10));
        adapter.terminateCall(ctx, id);
        clock.advance(Duration.ofMinutes(10));
        assertThat(adapter.getCall(ctx, id).status()).isEqualTo(NormalizedCallStatus.CANCELLED);
    }

    @Test
    void unknownCallIdIsRejected() {
        assertThatThrownBy(() -> adapter.getCall(ctx, "mock_missing")).isInstanceOf(ProviderException.class);
    }

    @Test
    void signedWebhookRoundTripsIntoTheSameNormalizedEvent() {
        var id = adapter.initiateCall(ctx, request("+919000000001", null)).providerCallId();
        var events = adapter.plannedEvents(id);
        assertThat(events).extracting(NormalizedCallEvent::type).contains(
                NormalizedEventType.STATUS_CHANGED, NormalizedEventType.TRANSCRIPT_READY,
                NormalizedEventType.RECORDING_READY, NormalizedEventType.ANALYSIS_READY, NormalizedEventType.USAGE_REPORTED);
        assertThat(events).extracting(NormalizedCallEvent::dedupKey).doesNotHaveDuplicates();

        var analysisEvent = events.stream().filter(e -> e.type() == NormalizedEventType.ANALYSIS_READY).findFirst().orElseThrow();
        var webhook = adapter.renderWebhook(ctx, analysisEvent);

        assertThat(adapter.verifyWebhook(ctx, webhook.body(), lowerCase(webhook.headers())).valid()).isTrue();
        var translated = adapter.translateWebhook(ctx, webhook.body(), webhook.headers());
        assertThat(translated).singleElement().satisfies(e -> {
            assertThat(e.dedupKey()).isEqualTo(analysisEvent.dedupKey());
            assertThat(e.correlationId()).isEqualTo("crm-call-1");
            assertThat(e.snapshot().analysis()).containsEntry("classification", "HOT");
        });

        // A redelivered webhook carries the same dedup key, so the CRM can ignore it.
        var again = adapter.translateWebhook(ctx, webhook.body(), webhook.headers());
        assertThat(again.get(0).dedupKey()).isEqualTo(translated.get(0).dedupKey());
    }

    @Test
    void rejectsTamperedStaleOrUnsignedWebhooks() {
        var id = adapter.initiateCall(ctx, request("+919000000002", null)).providerCallId();
        var webhook = adapter.renderWebhook(ctx, adapter.plannedEvents(id).get(0));

        assertThat(adapter.verifyWebhook(ctx, webhook.body().replace("RINGING", "COMPLETED"), webhook.headers()).valid()).isFalse();
        assertThat(adapter.verifyWebhook(ctx, webhook.body(), Map.of()).valid()).isFalse();

        var noSecret = new ProviderContext(ctx.tenantId(), ctx.providerConfigId(), null, null, null, null, null, null, null, null);
        assertThat(adapter.verifyWebhook(noSecret, webhook.body(), webhook.headers()).valid()).isFalse();

        clock.advance(Duration.ofMinutes(6));
        assertThat(adapter.verifyWebhook(ctx, webhook.body(), webhook.headers()).reason()).contains("tolerance");
    }

    @Test
    void malformedWebhookIsABadRequest() {
        assertThatThrownBy(() -> adapter.translateWebhook(ctx, "{not json", Map.of()))
                .isInstanceOfSatisfying(ProviderException.class,
                        e -> assertThat(e.getKind()).isEqualTo(ProviderErrorKind.BAD_REQUEST));
    }

    @Test
    void supportsHindiEnglishAndHinglish() {
        assertThat(adapter.supportsLanguage(VoiceLanguage.HINDI)).isTrue();
        assertThat(adapter.supportsLanguage(VoiceLanguage.ENGLISH_INDIA)).isTrue();
        assertThat(adapter.supportsLanguage(VoiceLanguage.HINGLISH)).isTrue();
        assertThat(adapter.capabilities().status()).isEqualTo(IntegrationStatus.AVAILABLE);
    }

    private static Map<String, String> lowerCase(Map<String, String> headers) {
        var out = new HashMap<String, String>();
        headers.forEach((k, v) -> out.put(k.toLowerCase(), v));
        return out;
    }

    static final class MutableClock extends Clock {
        private Instant now;
        MutableClock(Instant start) { this.now = start; }
        void advance(Duration d) { now = now.plus(d); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}

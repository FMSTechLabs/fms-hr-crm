package com.fms.hr_crm.tenant.voice.provider.mock;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.voice.provider.ProviderErrorKind;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.model.CallInitiationResult;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallEvent;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedEventType;
import com.fms.hr_crm.tenant.voice.provider.model.OutboundCallRequest;
import com.fms.hr_crm.tenant.voice.provider.model.PhoneNumbers;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCapabilities;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderContext;
import com.fms.hr_crm.tenant.voice.provider.model.TelephonyMode;
import com.fms.hr_crm.tenant.voice.provider.model.VoiceLanguage;
import com.fms.hr_crm.tenant.voice.provider.model.WebhookVerification;
import com.fms.hr_crm.tenant.voice.provider.support.HmacSigner;
import com.fms.hr_crm.tenant.voice.provider.support.WebhookHeaders;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sandbox provider: never dials anyone. Simulates a call's whole lifecycle from the scenario chosen by
 * {@link MockScenario}, reports status as time passes ({@link Clock}), and signs/verifies its webhooks
 * with HMAC-SHA256 exactly like a real provider integration would, so the CRM's webhook path is exercised.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MockVoiceProviderAdapter implements VoiceProviderAdapter {

    public static final String SIGNATURE_HEADER = "X-Mock-Signature";
    public static final String TIMESTAMP_HEADER = "X-Mock-Timestamp";
    static final Duration SIGNATURE_TOLERANCE = Duration.ofMinutes(5);

    private static final ProviderCapabilities CAPABILITIES = new ProviderCapabilities(
            ProviderType.MOCK,
            "Sandbox (mock)",
            IntegrationStatus.AVAILABLE,
            "Simulated calls for development and testing. No phone calls are made.",
            EnumSet.allOf(VoiceLanguage.class),
            EnumSet.of(TelephonyMode.NATIVE),
            true, true, true, true,
            List.of());

    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final MockCallSimulator simulator = new MockCallSimulator();
    private final Map<String, MockCall> calls = new ConcurrentHashMap<>();
    private final Map<String, String> callIdsByIdempotencyKey = new ConcurrentHashMap<>();

    @Override
    public ProviderType providerType() {
        return ProviderType.MOCK;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return CAPABILITIES;
    }

    @Override
    public CallInitiationResult initiateCall(ProviderContext context, OutboundCallRequest request) {
        if (!PhoneNumbers.isE164(request.toNumberE164())) {
            throw new ProviderException(ProviderType.MOCK, ProviderErrorKind.BAD_REQUEST,
                    "Phone number must be in E.164 format");
        }
        if (request.idempotencyKey() != null) {
            var existing = callIdsByIdempotencyKey.get(request.idempotencyKey());
            if (existing != null) {
                log.debug("Mock call reused for idempotency key, callId={}", existing);
                return new CallInitiationResult(existing, NormalizedCallStatus.QUEUED, calls.get(existing).startedAt());
            }
        }
        var callId = "mock_" + UUID.randomUUID();
        var scenario = MockScenario.resolve(request.toNumberE164(), request.variables());
        var startedAt = clock.instant();
        var timeline = simulator.timeline(callId, request.correlationId(), scenario, startedAt);
        calls.put(callId, new MockCall(scenario, startedAt, timeline, null));
        if (request.idempotencyKey() != null) {
            callIdsByIdempotencyKey.put(request.idempotencyKey(), callId);
        }
        log.info("Sandbox call {} accepted (scenario {}, to {})", callId, scenario, PhoneNumbers.mask(request.toNumberE164()));
        return new CallInitiationResult(callId, NormalizedCallStatus.QUEUED, startedAt);
    }

    @Override
    public ProviderCallSnapshot getCall(ProviderContext context, String providerCallId) {
        var call = findCall(providerCallId);
        var now = clock.instant();
        if (call.cancelledAt() != null) {
            var before = latestAt(call, call.cancelledAt());
            if (before == null || !before.status().isTerminal()) {
                return new ProviderCallSnapshot(providerCallId, NormalizedCallStatus.CANCELLED, call.startedAt(),
                        before == null ? null : before.answeredAt(), call.cancelledAt(),
                        before == null ? null : before.usage(), null, null, null, null, null, "Cancelled by CRM");
            }
        }
        var latest = latestAt(call, now);
        return latest != null ? latest : new ProviderCallSnapshot(providerCallId, NormalizedCallStatus.QUEUED,
                call.startedAt(), null, null, null, null, null, null, null, null, null);
    }

    @Override
    public void terminateCall(ProviderContext context, String providerCallId) {
        var call = findCall(providerCallId);
        if (call.cancelledAt() == null) {
            calls.put(providerCallId, call.withCancelledAt(clock.instant()));
            log.info("Sandbox call {} terminated", providerCallId);
        }
    }

    @Override
    public WebhookVerification verifyWebhook(ProviderContext context, String rawBody, Map<String, String> headers) {
        if (context.webhookSecret() == null || context.webhookSecret().isBlank()) {
            return WebhookVerification.rejected("No webhook secret configured");
        }
        var signature = WebhookHeaders.get(headers, SIGNATURE_HEADER);
        var timestamp = WebhookHeaders.get(headers, TIMESTAMP_HEADER);
        if (signature.isEmpty() || timestamp.isEmpty()) {
            return WebhookVerification.rejected("Missing signature headers");
        }
        long sentAt;
        try {
            sentAt = Long.parseLong(timestamp.get());
        } catch (NumberFormatException e) {
            return WebhookVerification.rejected("Malformed timestamp");
        }
        var age = Duration.between(Instant.ofEpochSecond(sentAt), clock.instant()).abs();
        if (age.compareTo(SIGNATURE_TOLERANCE) > 0) {
            return WebhookVerification.rejected("Timestamp outside tolerance");
        }
        var expected = HmacSigner.hmacSha256Hex(context.webhookSecret(), timestamp.get() + "." + rawBody);
        return HmacSigner.constantTimeEquals(expected, signature.get())
                ? WebhookVerification.ok()
                : WebhookVerification.rejected("Signature mismatch");
    }

    @Override
    public List<NormalizedCallEvent> translateWebhook(ProviderContext context, String rawBody, Map<String, String> headers) {
        try {
            var payload = objectMapper.readValue(rawBody, MockWebhookPayload.class);
            var type = NormalizedEventType.valueOf(payload.eventType());
            return List.of(new NormalizedCallEvent(payload.eventId(), payload.callId(), payload.correlationId(),
                    type, payload.occurredAt(), payload.call()));
        } catch (JsonProcessingException | IllegalArgumentException | NullPointerException e) {
            throw new ProviderException(ProviderType.MOCK, ProviderErrorKind.BAD_REQUEST, "Malformed mock webhook payload");
        }
    }

    /** All events the sandbox will deliver for a call (used by the sandbox webhook dispatcher and tests). */
    public List<NormalizedCallEvent> plannedEvents(String providerCallId) {
        return findCall(providerCallId).timeline();
    }

    /** Renders an event as a signed webhook request, the same way a real provider would send it. */
    public SignedWebhook renderWebhook(ProviderContext context, NormalizedCallEvent event) {
        try {
            var body = objectMapper.writeValueAsString(new MockWebhookPayload(event.dedupKey(), event.providerCallId(),
                    event.correlationId(), event.type().name(), event.occurredAt(), event.snapshot()));
            var timestamp = String.valueOf(clock.instant().getEpochSecond());
            var signature = HmacSigner.hmacSha256Hex(context.webhookSecret(), timestamp + "." + body);
            return new SignedWebhook(body, Map.of(SIGNATURE_HEADER, signature, TIMESTAMP_HEADER, timestamp,
                    "Content-Type", "application/json"));
        } catch (JsonProcessingException e) {
            throw new ProviderException(ProviderType.MOCK, ProviderErrorKind.BAD_REQUEST, "Could not render mock webhook");
        }
    }

    private MockCall findCall(String providerCallId) {
        var call = calls.get(providerCallId);
        if (call == null) {
            throw new ProviderException(ProviderType.MOCK, ProviderErrorKind.BAD_REQUEST, "Unknown sandbox call");
        }
        return call;
    }

    private static ProviderCallSnapshot latestAt(MockCall call, Instant at) {
        ProviderCallSnapshot latest = null;
        for (var event : call.timeline()) {
            if (!event.occurredAt().isAfter(at)) {
                latest = event.snapshot();
            }
        }
        return latest;
    }

    private record MockCall(MockScenario scenario, Instant startedAt, List<NormalizedCallEvent> timeline, Instant cancelledAt) {
        MockCall withCancelledAt(Instant at) {
            return new MockCall(scenario, startedAt, timeline, at);
        }
    }
}

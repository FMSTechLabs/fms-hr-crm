package com.fms.hr_crm.tenant.voice.provider.bolna;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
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
import feign.FeignException;
import feign.Request;
import feign.RetryableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Bolna (https://www.bolna.ai/docs) adapter, built only from the official API reference:
 * <ul>
 *   <li>Place a call: {@code POST /call} with {@code agent_id}, E.164 {@code recipient_phone_number},
 *       optional {@code from_phone_number} and {@code user_data}. Returns an {@code execution_id}.</li>
 *   <li>Status: {@code GET /executions/{execution_id}}. Stop: {@code POST /call/{execution_id}/stop}.</li>
 *   <li>Webhooks: Bolna posts the execution object to the agent's webhook URL on every status change.
 *       Bolna documents <b>no signature</b> for webhooks, so a webhook is only a hint: the CRM re-fetches the
 *       execution from the API before trusting it. Optionally a shared token header (added in the Bolna
 *       dashboard) is checked when a webhook secret is configured.</li>
 * </ul>
 * Bolna documents no idempotency key for POST /call, so the CRM never retries a call request whose
 * outcome is unknown (read timeout) to avoid ringing a customer twice.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BolnaVoiceProviderAdapter implements VoiceProviderAdapter {

    static final String DEFAULT_BASE_URL = "https://api.bolna.ai";
    static final String TOKEN_HEADER_SETTING = "webhook_token_header";
    static final String DEFAULT_TOKEN_HEADER = "X-Webhook-Token";

    private static final ProviderCapabilities CAPABILITIES = new ProviderCapabilities(
            ProviderType.BOLNA,
            "Bolna",
            IntegrationStatus.AVAILABLE,
            "Built from Bolna's official API docs (POST /call, GET /executions, stop, webhooks). Not yet tested "
                    + "against a live Bolna account. Language and voice come from the Bolna agent you configure; "
                    + "Bolna does not sign webhooks, so the CRM re-checks each one with the API.",
            EnumSet.of(VoiceLanguage.ENGLISH_INDIA, VoiceLanguage.HINDI),
            EnumSet.of(TelephonyMode.NATIVE, TelephonyMode.EXTERNAL_PROVIDER),
            true,
            true,
            false,
            false,
            List.of("https://www.bolna.ai/docs/api-reference/calls/make",
                    "https://www.bolna.ai/docs/api-reference/executions/get_execution",
                    "https://www.bolna.ai/docs/polling-call-status-webhooks",
                    "https://www.bolna.ai/docs/exotel-outbound-calls",
                    "https://www.bolna.ai/docs/vobiz-outbound-calls"));

    private final BolnaApiClient client;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Override
    public ProviderType providerType() {
        return ProviderType.BOLNA;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return CAPABILITIES;
    }

    @Override
    public CallInitiationResult initiateCall(ProviderContext context, OutboundCallRequest request) {
        requireCredentials(context);
        if (context.providerAgentId() == null || context.providerAgentId().isBlank()) {
            throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.BAD_REQUEST, "No Bolna agent id configured");
        }
        if (!PhoneNumbers.isE164(request.toNumberE164())) {
            throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.INVALID_NUMBER, "Phone number must be in E.164 format");
        }
        var body = new BolnaMakeCallRequest(context.providerAgentId(), request.toNumberE164(),
                blankToNull(context.fromNumber()), request.variables().isEmpty() ? null : request.variables());
        var response = execute(context, true, () -> client.makeCall(baseUri(context), options(context), bearer(context), body));
        var executionId = BolnaExecutionMapper.text(response, "execution_id");
        if (executionId == null || executionId.isBlank()) {
            // The request reached Bolna but we cannot track the call; do not retry (it may have been placed).
            throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.TIMEOUT_UNCERTAIN,
                    "Bolna accepted the request but returned no execution id");
        }
        log.info("Bolna call queued: execution {} for CRM call {} (to {})", executionId, request.correlationId(),
                PhoneNumbers.mask(request.toNumberE164()));
        return new CallInitiationResult(executionId, NormalizedCallStatus.QUEUED, clock.instant());
    }

    @Override
    public ProviderCallSnapshot getCall(ProviderContext context, String providerCallId) {
        requireCredentials(context);
        var execution = execute(context, false,
                () -> client.getExecution(baseUri(context), options(context), bearer(context), providerCallId));
        return BolnaExecutionMapper.toSnapshot(execution, context.settings());
    }

    @Override
    public void terminateCall(ProviderContext context, String providerCallId) {
        requireCredentials(context);
        execute(context, false, () -> client.stopCall(baseUri(context), options(context), bearer(context), providerCallId));
        log.info("Bolna execution {} stopped", providerCallId);
    }

    /**
     * Bolna does not sign webhooks. If a webhook secret is configured, the request must carry it in a header
     * (set as a custom header in the Bolna dashboard). Either way the payload is re-fetched before use.
     */
    @Override
    public WebhookVerification verifyWebhook(ProviderContext context, String rawBody, Map<String, String> headers) {
        if (context.webhookSecret() == null || context.webhookSecret().isBlank()) {
            return WebhookVerification.ok();
        }
        var headerName = context.settings().getOrDefault(TOKEN_HEADER_SETTING, DEFAULT_TOKEN_HEADER);
        var token = WebhookHeaders.get(headers, headerName);
        if (token.isEmpty()) {
            return WebhookVerification.rejected("Missing " + headerName + " header");
        }
        return HmacSigner.constantTimeEquals(context.webhookSecret(), token.get())
                ? WebhookVerification.ok()
                : WebhookVerification.rejected("Webhook token mismatch");
    }

    @Override
    public List<NormalizedCallEvent> translateWebhook(ProviderContext context, String rawBody, Map<String, String> headers) {
        JsonNode payload;
        try {
            payload = objectMapper.readTree(rawBody);
        } catch (JsonProcessingException e) {
            throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.BAD_REQUEST, "Malformed Bolna webhook payload");
        }
        if (payload == null || !payload.isObject() || BolnaExecutionMapper.text(payload, "id") == null) {
            throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.BAD_REQUEST, "Bolna webhook has no execution id");
        }
        var snapshot = BolnaExecutionMapper.toSnapshot(payload, context.settings());
        var updatedAt = BolnaExecutionMapper.text(payload, "updated_at");
        var rawStatus = BolnaExecutionMapper.text(payload, "status");
        var dedupKey = "bolna:" + snapshot.providerCallId() + ":" + rawStatus + ":" + updatedAt;
        var occurredAt = BolnaExecutionMapper.parseTime(updatedAt);
        return List.of(new NormalizedCallEvent(dedupKey, snapshot.providerCallId(), null, NormalizedEventType.STATUS_CHANGED,
                occurredAt == null ? clock.instant() : occurredAt, snapshot));
    }

    private JsonNode execute(ProviderContext context, boolean sendsCall, java.util.function.Supplier<JsonNode> call) {
        try {
            return call.get();
        } catch (RetryableException e) {
            // I/O problem before a response arrived. A connect failure means nothing was sent: safe to retry.
            // A read timeout after POST /call means the call may already be placed: never retry that.
            boolean readTimeout = e.getCause() instanceof SocketTimeoutException
                    && !String.valueOf(e.getCause().getMessage()).toLowerCase(Locale.ROOT).contains("connect");
            if (readTimeout && sendsCall) {
                throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.TIMEOUT_UNCERTAIN,
                        "Bolna did not respond in time; the call may or may not have been placed", e);
            }
            throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.UNAVAILABLE, "Bolna could not be reached", e);
        } catch (FeignException e) {
            throw translate(e);
        }
    }

    private ProviderException translate(FeignException e) {
        var status = e.status();
        var detail = BolnaExecutionMapper.maskDigits(errorMessage(e));
        var kind = switch (status) {
            case 401, 403 -> ProviderErrorKind.AUTHENTICATION;
            case 429 -> ProviderErrorKind.RATE_LIMITED;
            case 400, 404, 422 -> ProviderErrorKind.BAD_REQUEST;
            default -> status >= 500 ? ProviderErrorKind.UNAVAILABLE : ProviderErrorKind.BAD_REQUEST;
        };
        log.warn("Bolna API returned HTTP {} ({})", status, kind);
        return new ProviderException(ProviderType.BOLNA, kind,
                "Bolna returned HTTP " + status + (detail == null ? "" : ": " + detail), e);
    }

    /** Reads only the "message" field of Bolna's error body, shortened; never the whole body. */
    private String errorMessage(FeignException e) {
        try {
            var body = e.contentUTF8();
            if (body == null || body.isBlank()) {
                return null;
            }
            var message = BolnaExecutionMapper.text(objectMapper.readTree(body), "message");
            return message == null ? null : message.length() > 200 ? message.substring(0, 200) : message;
        } catch (JsonProcessingException | RuntimeException ignored) {
            return null;
        }
    }

    private static void requireCredentials(ProviderContext context) {
        if (context.apiKey() == null || context.apiKey().isBlank()) {
            throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.AUTHENTICATION,
                    "Bolna API key is not set on the server");
        }
    }

    private static URI baseUri(ProviderContext context) {
        var base = context.baseUrl() == null || context.baseUrl().isBlank() ? DEFAULT_BASE_URL : context.baseUrl();
        return URI.create(base.endsWith("/") ? base.substring(0, base.length() - 1) : base);
    }

    private static Request.Options options(ProviderContext context) {
        return new Request.Options(context.connectTimeout().toMillis(), TimeUnit.MILLISECONDS,
                context.readTimeout().toMillis(), TimeUnit.MILLISECONDS, false);
    }

    private static String bearer(ProviderContext context) {
        return "Bearer " + context.apiKey();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}

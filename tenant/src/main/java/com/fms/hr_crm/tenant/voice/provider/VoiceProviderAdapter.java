package com.fms.hr_crm.tenant.voice.provider;

import com.fms.hr_crm.tenant.voice.provider.model.CallInitiationResult;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallEvent;
import com.fms.hr_crm.tenant.voice.provider.model.OutboundCallRequest;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCapabilities;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderContext;
import com.fms.hr_crm.tenant.voice.provider.model.VoiceLanguage;
import com.fms.hr_crm.tenant.voice.provider.model.WebhookVerification;

import java.util.List;
import java.util.Map;

/**
 * Provider-independent contract for AI voice providers (Sarvam, Vapi, Retell, Gnani, Bolna, mock, ...).
 *
 * <p>Rules for implementations:
 * <ul>
 *   <li>Stateless with respect to configuration: everything tenant-specific arrives in {@link ProviderContext}.</li>
 *   <li>Provider request/response DTOs stay inside the adapter's own package.</li>
 *   <li>Only {@link ProviderException} may escape; never log API keys, phone numbers or transcripts.</li>
 *   <li>Adapters translate webhooks into {@link NormalizedCallEvent}s. They never touch leads, tasks or
 *       campaigns: the CRM decides what an event means.</li>
 * </ul>
 */
public interface VoiceProviderAdapter {

    ProviderType providerType();

    /** What this provider can do and whether the integration is verified or still pending. */
    ProviderCapabilities capabilities();

    /** Places an outbound call. Must not block for the duration of the call. */
    CallInitiationResult initiateCall(ProviderContext context, OutboundCallRequest request);

    /** Current status, usage and (when available) transcript/recording references of a call. */
    ProviderCallSnapshot getCall(ProviderContext context, String providerCallId);

    /** Best-effort hang-up / cancel. */
    void terminateCall(ProviderContext context, String providerCallId);

    /** Checks the webhook's authenticity (signature, timestamp) before anything is processed. */
    WebhookVerification verifyWebhook(ProviderContext context, String rawBody, Map<String, String> headers);

    /** Translates a verified webhook into zero or more normalized events, each with a stable dedup key. */
    List<NormalizedCallEvent> translateWebhook(ProviderContext context, String rawBody, Map<String, String> headers);

    default boolean supportsLanguage(VoiceLanguage language) {
        return capabilities().languages().contains(language);
    }
}

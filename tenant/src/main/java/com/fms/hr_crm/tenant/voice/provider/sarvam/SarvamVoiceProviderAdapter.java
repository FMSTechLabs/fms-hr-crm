package com.fms.hr_crm.tenant.voice.provider.sarvam;

import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCapabilities;
import com.fms.hr_crm.tenant.voice.provider.model.TelephonyMode;
import com.fms.hr_crm.tenant.voice.provider.pending.PendingVoiceProviderAdapter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Sarvam AI adapter. <b>Integration pending</b>: no HTTP calls are made yet.
 *
 * <p>Checked against the official docs on 2026-12-12: Sarvam documents an Instant Outbound API (scoped by organization and workspace) that POSTs a webhook after each attempt, a Campaigns API, and telephony guides for Exotel, Twilio, Smartflo, Pulse, Intalk, Vobiz and Plivo, or a rented number.
 *
 * <p>Languages, recording, transcript and cost-reporting support are left unset until confirmed in the
 * provider's docs during integration. Provider-specific DTOs, the Feign client, the webhook translator and
 * the signature verifier will live in this package only.
 */
@Component
@Slf4j
public class SarvamVoiceProviderAdapter extends PendingVoiceProviderAdapter {

    private static final ProviderCapabilities CAPABILITIES = new ProviderCapabilities(
            ProviderType.SARVAM,
            "Sarvam AI",
            IntegrationStatus.PENDING,
            "Instant Outbound API and call webhooks are documented; auth header and request body must be confirmed from Sarvam's OpenAPI spec before implementation.",
            Set.of(),
            Set.of(TelephonyMode.NATIVE, TelephonyMode.EXTERNAL_PROVIDER),
            false,
            false,
            false,
            false,
            List.of("https://docs.sarvam.ai/voice-agents/api/instant-outbound/create.md", "https://docs.sarvam.ai/conversations/deploy/overview.md"));

    @Override
    public ProviderType providerType() {
        return ProviderType.SARVAM;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return CAPABILITIES;
    }
}

package com.fms.hr_crm.tenant.voice.provider.vapi;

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
 * Vapi adapter. <b>Integration pending</b>: no HTTP calls are made yet.
 *
 * <p>Checked against the official docs on 2026-12-12: outbound calls use {@code POST https://api.vapi.ai/call} with {@code assistantId} or an inline {@code assistant}, {@code phoneNumberId} and {@code customer.number} (Bearer key). Webhooks go to the server URL configured on the assistant or phone number.
 *
 * <p>Languages, recording, transcript and cost-reporting support are left unset until confirmed in the
 * provider's docs during integration. Provider-specific DTOs, the Feign client, the webhook translator and
 * the signature verifier will live in this package only.
 */
@Component
@Slf4j
public class VapiVoiceProviderAdapter extends PendingVoiceProviderAdapter {

    private static final ProviderCapabilities CAPABILITIES = new ProviderCapabilities(
            ProviderType.VAPI,
            "Vapi",
            IntegrationStatus.PENDING,
            "API verified (POST /call), but Indian numbers may not be supported because TRAI requires SIP termination in India. Confirm with Vapi before enabling.",
            Set.of(),
            Set.of(TelephonyMode.NATIVE, TelephonyMode.SIP_TRUNK),
            false,
            false,
            false,
            false,
            List.of("https://docs.vapi.ai/api-reference/calls/create-phone-call", "https://docs.vapi.ai/api-reference/webhooks/server-message.md"));

    @Override
    public ProviderType providerType() {
        return ProviderType.VAPI;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return CAPABILITIES;
    }
}

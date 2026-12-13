package com.fms.hr_crm.tenant.voice.provider.retell;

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
 * Retell AI adapter. <b>Integration pending</b>: no HTTP calls are made yet.
 *
 * <p>Checked against the official docs on 2026-12-12: outbound calls use {@code POST /v2/create-phone-call} with a {@code from_number} bought or imported into Retell and an E.164 {@code to_number}. Webhooks carry {@code x-retell-signature} ({@code v=<ms timestamp>,d=<hex>}) verified with the webhook-badged API key.
 *
 * <p>Languages, recording, transcript and cost-reporting support are left unset until confirmed in the
 * provider's docs during integration. Provider-specific DTOs, the Feign client, the webhook translator and
 * the signature verifier will live in this package only.
 */
@Component
@Slf4j
public class RetellVoiceProviderAdapter extends PendingVoiceProviderAdapter {

    private static final ProviderCapabilities CAPABILITIES = new ProviderCapabilities(
            ProviderType.RETELL,
            "Retell AI",
            IntegrationStatus.PENDING,
            "API verified (POST /v2/create-phone-call) with signed webhooks (x-retell-signature). India calling via Exotel elastic SIP is documented by Exotel; confirm Indian SIP termination with Retell.",
            Set.of(),
            Set.of(TelephonyMode.NATIVE, TelephonyMode.SIP_TRUNK),
            false,
            false,
            false,
            true,
            List.of("https://docs.retellai.com/api-references/create-phone-call.md", "https://docs.retellai.com/features/secure-webhook.md", "https://docs.exotel.com/dynamic-sip-trunking/connect-exotel-sip-trunking-to-retell-ai"));

    @Override
    public ProviderType providerType() {
        return ProviderType.RETELL;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return CAPABILITIES;
    }
}

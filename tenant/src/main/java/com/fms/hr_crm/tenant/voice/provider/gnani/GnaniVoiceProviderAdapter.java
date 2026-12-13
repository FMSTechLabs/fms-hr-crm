package com.fms.hr_crm.tenant.voice.provider.gnani;

import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCapabilities;
import com.fms.hr_crm.tenant.voice.provider.pending.PendingVoiceProviderAdapter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Gnani.ai (Inya) adapter. <b>Integration pending</b>: no HTTP calls are made yet.
 *
 * <p>Checked against the official docs on 2026-12-12: the public docs only describe a test call, {@code POST https://api.inya.ai/platform/v1/agents/{botId}/trigger_call} with an {@code x-api-key} header. Production outbound access and webhooks are arranged through the account manager.
 *
 * <p>Languages, recording, transcript and cost-reporting support are left unset until confirmed in the
 * provider's docs during integration. Provider-specific DTOs, the Feign client, the webhook translator and
 * the signature verifier will live in this package only.
 */
@Component
@Slf4j
public class GnaniVoiceProviderAdapter extends PendingVoiceProviderAdapter {

    private static final ProviderCapabilities CAPABILITIES = new ProviderCapabilities(
            ProviderType.GNANI,
            "Gnani.ai (Inya)",
            IntegrationStatus.PENDING,
            "Only a test-call endpoint is publicly documented. Production outbound calling needs numbers registered through the Gnani account team.",
            Set.of(),
            Set.of(),
            false,
            false,
            false,
            false,
            List.of("https://docs.gnani.ai/Platform/Trigger_Call"));

    @Override
    public ProviderType providerType() {
        return ProviderType.GNANI;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return CAPABILITIES;
    }
}

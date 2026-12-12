package com.fms.hr_crm.tenant.voice.provider.bolna;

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
 * Bolna adapter. <b>Integration pending</b>: no HTTP calls are made yet.
 *
 * <p>Checked against the official docs on 2026-12-12: outbound calls are placed with {@code POST https://api.bolna.ai/call} (Bearer key; {@code agent_id} and E.164 {@code recipient_phone_number} required; optional {@code from_phone_number}, {@code scheduled_at}, {@code user_data}) and return an execution id. Exotel and Vobiz outbound setups are documented. Webhook signature scheme still to confirm.
 *
 * <p>Languages, recording, transcript and cost-reporting support are left unset until confirmed in the
 * provider's docs during integration. Provider-specific DTOs, the Feign client, the webhook translator and
 * the signature verifier will live in this package only.
 */
@Component
@Slf4j
public class BolnaVoiceProviderAdapter extends PendingVoiceProviderAdapter {

    private static final ProviderCapabilities CAPABILITIES = new ProviderCapabilities(
            ProviderType.BOLNA,
            "Bolna",
            IntegrationStatus.PENDING,
            "API shape verified (POST /call with agent_id and recipient_phone_number). Needs an API key, a Bolna agent and a caller number; planned for Phase 2.",
            Set.of(),
            Set.of(TelephonyMode.NATIVE, TelephonyMode.EXTERNAL_PROVIDER),
            false,
            false,
            false,
            false,
            List.of("https://www.bolna.ai/docs/api-reference/calls/make", "https://www.bolna.ai/docs/exotel-outbound-calls", "https://www.bolna.ai/docs/vobiz-outbound-calls"));

    @Override
    public ProviderType providerType() {
        return ProviderType.BOLNA;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return CAPABILITIES;
    }
}

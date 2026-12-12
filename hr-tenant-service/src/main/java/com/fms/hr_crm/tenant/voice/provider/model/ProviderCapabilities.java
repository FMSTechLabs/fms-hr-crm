package com.fms.hr_crm.tenant.voice.provider.model;

import com.fms.hr_crm.tenant.voice.provider.ProviderType;

import java.util.List;
import java.util.Set;

/**
 * What a provider supports. Values are only set to true/listed when confirmed in the provider's official docs;
 * anything unconfirmed stays false/empty and is explained in {@code statusNote}.
 */
public record ProviderCapabilities(
        ProviderType type,
        String displayName,
        IntegrationStatus status,
        String statusNote,
        Set<VoiceLanguage> languages,
        Set<TelephonyMode> telephonyModes,
        boolean recordings,
        boolean transcripts,
        boolean providerReportedCost,
        boolean signedWebhooks,
        List<String> documentationUrls
) {
    public ProviderCapabilities {
        languages = languages == null ? Set.of() : Set.copyOf(languages);
        telephonyModes = telephonyModes == null ? Set.of() : Set.copyOf(telephonyModes);
        documentationUrls = documentationUrls == null ? List.of() : List.copyOf(documentationUrls);
    }
}

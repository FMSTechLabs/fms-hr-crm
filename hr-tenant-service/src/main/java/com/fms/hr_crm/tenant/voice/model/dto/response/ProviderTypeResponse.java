package com.fms.hr_crm.tenant.voice.model.dto.response;

import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCapabilities;
import com.fms.hr_crm.tenant.voice.provider.model.TelephonyMode;

import java.util.List;

public record ProviderTypeResponse(
        ProviderType type,
        String displayName,
        IntegrationStatus status,
        String statusNote,
        List<LanguageResponse> languages,
        List<TelephonyMode> telephonyModes,
        boolean recordings,
        boolean transcripts,
        boolean providerReportedCost,
        boolean signedWebhooks,
        List<String> documentationUrls
) {
    public record LanguageResponse(String code, String name) {}

    public static ProviderTypeResponse from(ProviderCapabilities c) {
        return new ProviderTypeResponse(c.type(), c.displayName(), c.status(), c.statusNote(),
                c.languages().stream().sorted()
                        .map(l -> new LanguageResponse(l.code(), l.displayName())).toList(),
                c.telephonyModes().stream().sorted().toList(),
                c.recordings(), c.transcripts(), c.providerReportedCost(), c.signedWebhooks(), c.documentationUrls());
    }
}

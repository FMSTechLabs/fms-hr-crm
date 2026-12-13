package com.fms.hr_crm.tenant.voice.provider.model;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Resolved configuration for one adapter call. Built by the CRM from a provider configuration row;
 * secrets are resolved from the environment just before use and never persisted or logged.
 */
public record ProviderContext(
        UUID tenantId,
        UUID providerConfigId,
        String baseUrl,
        String apiKey,
        String webhookSecret,
        String providerAgentId,
        String fromNumber,
        Map<String, String> settings,
        Duration connectTimeout,
        Duration readTimeout
) {
    public ProviderContext {
        settings = settings == null ? Map.of() : Map.copyOf(settings);
    }

    /** Masks secrets so a context can never leak through logging. */
    @Override
    public String toString() {
        return "ProviderContext[tenantId=" + tenantId + ", providerConfigId=" + providerConfigId
                + ", baseUrl=" + baseUrl + ", apiKey=" + (apiKey == null ? "<none>" : "****")
                + ", webhookSecret=" + (webhookSecret == null ? "<none>" : "****") + "]";
    }
}

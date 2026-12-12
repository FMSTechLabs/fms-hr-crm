package com.fms.hr_crm.tenant.voice.model.dto.response;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceProviderConfig;
import com.fms.hr_crm.tenant.voice.model.enums.CallerNumberPurpose;
import com.fms.hr_crm.tenant.voice.model.enums.TelephonyProvider;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/** Never contains secret values: only the variable names and whether they are set on the server. */
public record VoiceProviderConfigResponse(
        UUID id,
        String name,
        ProviderType providerType,
        IntegrationStatus integrationStatus,
        TelephonyProvider telephonyProvider,
        String baseUrl,
        String credentialRef,
        boolean credentialConfigured,
        String webhookSecretRef,
        boolean webhookSecretConfigured,
        String providerAgentId,
        String fromNumber,
        CallerNumberPurpose callerNumberPurpose,
        Map<String, String> settings,
        boolean enabled,
        boolean defaultConfig,
        int maxConcurrentCalls,
        int requestsPerSecond,
        int connectTimeoutMs,
        int readTimeoutMs,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String webhookUrl
) {
    public static VoiceProviderConfigResponse from(VoiceProviderConfig c, IntegrationStatus status,
                                                   Map<String, String> settings,
                                                   boolean credentialConfigured, boolean webhookSecretConfigured,
                                                   String webhookUrl) {
        return new VoiceProviderConfigResponse(c.getId(), c.getName(), c.getProviderType(), status,
                c.getTelephonyProvider(), c.getBaseUrl(), c.getCredentialRef(), credentialConfigured,
                c.getWebhookSecretRef(), webhookSecretConfigured, c.getProviderAgentId(), c.getFromNumber(),
                c.getCallerNumberPurpose(), settings, c.isEnabled(), c.isDefaultConfig(), c.getMaxConcurrentCalls(),
                c.getRequestsPerSecond(), c.getConnectTimeoutMs(), c.getReadTimeoutMs(),
                c.getCreatedAt(), c.getUpdatedAt(), webhookUrl);
    }
}

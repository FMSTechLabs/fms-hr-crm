package com.fms.hr_crm.tenant.voice.model.dto.request;

import com.fms.hr_crm.tenant.voice.credentials.EnvironmentCredentialResolver;
import com.fms.hr_crm.tenant.voice.model.enums.CallerNumberPurpose;
import com.fms.hr_crm.tenant.voice.model.enums.TelephonyProvider;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.model.PhoneNumbers;
import jakarta.validation.constraints.*;

import java.util.Map;

/**
 * credentialRef / webhookSecretRef are the NAMES of environment variables (VOICE_...), never the secrets.
 */
public record CreateVoiceProviderConfigRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull ProviderType providerType,
        TelephonyProvider telephonyProvider,
        @Size(max = 500) @Pattern(regexp = "^https://\\S+$", message = "must be an https URL") String baseUrl,
        @Pattern(regexp = EnvironmentCredentialResolver.REFERENCE_REGEX, message = "must be an environment variable name starting with VOICE_") String credentialRef,
        @Pattern(regexp = EnvironmentCredentialResolver.REFERENCE_REGEX, message = "must be an environment variable name starting with VOICE_") String webhookSecretRef,
        @Size(max = 200) String providerAgentId,
        @Pattern(regexp = PhoneNumbers.E164_REGEX, message = "must be in E.164 format, e.g. +911234567890") String fromNumber,
        CallerNumberPurpose callerNumberPurpose,
        Map<@Size(max = 100) String, @Size(max = 1000) String> settings,
        Boolean enabled,
        Boolean defaultConfig,
        @Min(1) @Max(500) Integer maxConcurrentCalls,
        @Min(1) @Max(100) Integer requestsPerSecond,
        @Min(100) @Max(60000) Integer connectTimeoutMs,
        @Min(500) @Max(120000) Integer readTimeoutMs
) {}

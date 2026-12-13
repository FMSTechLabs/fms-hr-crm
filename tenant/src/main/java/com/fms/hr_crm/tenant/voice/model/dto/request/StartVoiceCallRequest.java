package com.fms.hr_crm.tenant.voice.model.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Start one AI call to a lead. Without {@code providerConfigId} the tenant's default provider is used. */
public record StartVoiceCallRequest(
        @NotNull UUID leadId,
        UUID providerConfigId
) {}

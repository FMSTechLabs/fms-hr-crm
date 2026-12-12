package com.fms.hr_crm.tenant.voice.model.dto.response;

import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;

import java.util.List;
import java.util.UUID;

/** Result of "Test configuration": whether this config could place calls now, and why not. No call is made. */
public record ProviderReadinessResponse(
        UUID providerConfigId,
        ProviderType providerType,
        IntegrationStatus integrationStatus,
        boolean ready,
        List<String> issues
) {}

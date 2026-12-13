package com.fms.hr_crm.tenant.voice.provider.mock;

import com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot;

import java.time.Instant;

/** The mock provider's own webhook wire format (kept inside the mock package like any provider DTO). */
record MockWebhookPayload(
        String eventId,
        String callId,
        String correlationId,
        String eventType,
        Instant occurredAt,
        ProviderCallSnapshot call
) {}

package com.fms.hr_crm.tenant.voice.provider.model;

import java.time.Instant;

/**
 * One provider event translated into CRM terms.
 *
 * @param dedupKey      stable key for this event; a redelivered webhook yields the same key (idempotency)
 * @param correlationId the CRM call id passed to the provider at initiation, when the provider echoes it
 */
public record NormalizedCallEvent(
        String dedupKey,
        String providerCallId,
        String correlationId,
        NormalizedEventType type,
        Instant occurredAt,
        ProviderCallSnapshot snapshot
) {}

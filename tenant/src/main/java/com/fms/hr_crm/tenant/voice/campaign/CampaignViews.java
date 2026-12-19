package com.fms.hr_crm.tenant.voice.campaign;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What the campaign screens show. */
public final class CampaignViews {

    private CampaignViews() {
    }

    public record CreateRequest(String name, String description, UUID providerConfigId, Integer maxConcurrentCalls,
                                Integer maxAttempts, Integer retryAfterMinutes, Instant scheduledStartAt,
                                CampaignFilter filter) {
    }

    public record Skipped(UUID leadId, String name, String reason) {
    }

    public record Preview(int matched, int callable, List<Skipped> skipped) {
    }

    public record Counts(long total, long pending, long calling, long done, long skipped, long exhausted) {
    }

    public record Campaign(UUID id, String name, String description, UUID providerConfigId, CampaignStatus status,
                           int maxConcurrentCalls, int maxAttempts, int retryAfterMinutes, Instant scheduledStartAt,
                           Instant startedAt, Instant finishedAt, String pausedReason, Counts counts, java.time.LocalDateTime createdAt) {
    }

    public record Lead(UUID leadId, String name, String phone, CampaignLeadStatus status, int attempts,
                       Instant nextAttemptAt, UUID lastCallId, String lastOutcome, String skipReason) {
    }
}

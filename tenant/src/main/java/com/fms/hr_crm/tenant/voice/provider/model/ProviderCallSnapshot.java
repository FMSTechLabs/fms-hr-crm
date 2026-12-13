package com.fms.hr_crm.tenant.voice.provider.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Everything the provider currently knows about one call, normalized.
 * Capabilities differ per provider, so transcript, recording, summary and analysis may be empty.
 */
public record ProviderCallSnapshot(
        String providerCallId,
        NormalizedCallStatus status,
        Instant startedAt,
        Instant answeredAt,
        Instant endedAt,
        CallUsage usage,
        String recordingUrl,
        List<TranscriptSegment> transcript,
        String summary,
        Map<String, String> analysis,
        String errorCode,
        String errorMessage
) {
    public ProviderCallSnapshot {
        transcript = transcript == null ? List.of() : List.copyOf(transcript);
        analysis = analysis == null ? Map.of() : Map.copyOf(analysis);
        usage = usage == null ? CallUsage.none() : usage;
    }
}

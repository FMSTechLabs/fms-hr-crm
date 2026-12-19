package com.fms.hr_crm.tenant.voice.compliance;

import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallTranscriptRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/**
 * Removes recordings links and transcripts older than the agency keeps them. The call itself, its outcome and
 * its cost stay, so history and billing are unchanged.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RetentionService {

    public record Purged(int recordings, int transcripts) {
    }

    private final CallingRulesRepository rules;
    private final VoiceCallRepository calls;
    private final VoiceCallTranscriptRepository transcripts;
    private final Clock clock;

    @Transactional
    public Purged purge(UUID tenantId) {
        var saved = rules.findByTenantId(tenantId).orElse(null);
        if (saved == null) {
            return new Purged(0, 0);
        }
        int recordings = 0;
        int removedTranscripts = 0;
        if (saved.getRecordingRetentionDays() != null) {
            var cutoff = clock.instant().minus(Duration.ofDays(saved.getRecordingRetentionDays()));
            for (var call : calls.findAllByTenantIdAndEndedAtBeforeAndRecordingUrlIsNotNull(tenantId, cutoff)) {
                call.setRecordingUrl(null);
                calls.save(call);
                recordings++;
            }
        }
        if (saved.getTranscriptRetentionDays() != null) {
            var cutoff = clock.instant().minus(Duration.ofDays(saved.getTranscriptRetentionDays()));
            var old = transcripts.findAllEndedBefore(tenantId, cutoff);
            transcripts.deleteAll(old);
            removedTranscripts = old.size();
        }
        if (recordings + removedTranscripts > 0) {
            log.info("Retention for tenant {}: {} recording links and {} transcripts removed", tenantId, recordings, removedTranscripts);
        }
        return new Purged(recordings, removedTranscripts);
    }
}

package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.tenant.voice.config.VoiceCallingProperties;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.repository.VoiceJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Puts background work on the database-backed queue. HTTP requests only enqueue; the worker does the work. */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceJobQueue {

    private final VoiceJobRepository repository;
    private final VoiceCallingProperties properties;
    private final Clock clock;

    public VoiceJob enqueue(UUID tenantId, VoiceJobType type, UUID referenceId, String payload, Duration delay) {
        var job = repository.save(VoiceJob.builder()
                .tenantId(tenantId)
                .jobType(type)
                .referenceId(referenceId)
                .payload(payload)
                .status(VoiceJobStatus.PENDING)
                .runAt(clock.instant().plus(delay == null ? Duration.ZERO : delay))
                .attempts(0)
                .maxAttempts(properties.maxAttempts())
                .build());
        log.debug("Enqueued {} job {} for {} (delay {})", type, job.getId(), referenceId, delay);
        return job;
    }

    /** True when an unfinished job of this type already exists for the reference (avoids duplicate pollers). */
    public boolean hasOpenJob(UUID referenceId, VoiceJobType type) {
        return !repository.findAllByReferenceIdAndJobTypeAndStatusIn(referenceId, type,
                List.of(VoiceJobStatus.PENDING, VoiceJobStatus.RUNNING)).isEmpty();
    }
}

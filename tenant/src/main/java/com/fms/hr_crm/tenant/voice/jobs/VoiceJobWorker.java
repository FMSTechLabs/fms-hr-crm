package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.tenant.TenantExecutor;
import com.fms.hr_crm.tenant.voice.config.VoiceCallingProperties;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.repository.VoiceJobRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Runs due jobs from the queue. Each job is claimed with an atomic conditional update, so with several
 * service instances a job still runs on exactly one of them. Failed jobs back off exponentially and end up
 * in the {@link VoiceJobStatus#DEAD} (dead-letter) state after {@code maxAttempts}.
 */
@Component
@Slf4j
public class VoiceJobWorker {

    static final Duration BASE_BACKOFF = Duration.ofSeconds(5);
    static final Duration MAX_BACKOFF = Duration.ofMinutes(5);

    private final VoiceJobRepository repository;
    private final VoiceCallingProperties properties;
    private final Clock clock;
    private final TenantDirectoryApi tenantDirectory;
    private final TenantExecutor tenantExecutor;
    private final Map<VoiceJobType, VoiceJobHandler> handlers = new EnumMap<>(VoiceJobType.class);

    public VoiceJobWorker(VoiceJobRepository repository, VoiceCallingProperties properties, Clock clock,
                          TenantDirectoryApi tenantDirectory, TenantExecutor tenantExecutor,
                          List<VoiceJobHandler> handlerBeans) {
        this.repository = repository;
        this.tenantDirectory = tenantDirectory;
        this.tenantExecutor = tenantExecutor;
        this.properties = properties;
        this.clock = clock;
        for (var handler : handlerBeans) {
            if (handlers.putIfAbsent(handler.type(), handler) != null) {
                throw new IllegalStateException("Two handlers registered for job type " + handler.type());
            }
        }
        log.info("Voice job handlers registered: {}", handlers.keySet());
    }

    @Scheduled(fixedDelayString = "${voice.calling.worker-delay-ms:1000}", initialDelayString = "${voice.calling.worker-initial-delay-ms:5000}")
    public void tick() {
        if (properties.workerEnabled()) {
            runDueJobs();
        }
    }

    /**
     * Claims and runs every job that is due now, tenant by tenant (each tenant's jobs are in its own schema; only
     * ACTIVE and TRIAL tenants run). One tenant failing does not stop the others. Returns how many jobs ran.
     */
    public int runDueJobs() {
        int ran = 0;
        for (var tenantId : tenantDirectory.listActiveTenantIds()) {
            try {
                ran += tenantExecutor.callAs(tenantId, this::runDueJobsOfCurrentTenant);
            } catch (RuntimeException e) {
                log.error("Voice jobs of tenant {} could not run: {}", tenantId, e.toString());
            }
        }
        return ran;
    }

    private int runDueJobsOfCurrentTenant() {
        var now = clock.instant();
        var ids = repository.findDueJobIds(now, PageRequest.of(0, properties.workerBatchSize()));
        int ran = 0;
        for (UUID id : ids) {
            if (repository.claim(id, now, now.plusSeconds(properties.jobLockSeconds())) == 1) {
                repository.findById(id).ifPresent(this::run);
                ran++;
            }
        }
        return ran;
    }

    private void run(VoiceJob job) {
        var handler = handlers.get(job.getJobType());
        if (handler == null) {
            finish(job, VoiceJobStatus.DEAD, "No handler for job type " + job.getJobType());
            return;
        }
        try {
            var outcome = handler.handle(job);
            if (outcome.finished()) {
                finish(job, VoiceJobStatus.DONE, null);
            } else {
                job.setAttempts(Math.max(0, job.getAttempts() - 1)); // waiting is not a failure
                reschedule(job, outcome.runAgainAfter(), outcome.note());
            }
        } catch (ProviderException e) {
            if (e.isRetryable() && job.getAttempts() < job.getMaxAttempts()) {
                log.warn("{} job {} failed (attempt {}/{}), retrying: {}", job.getJobType(), job.getId(),
                        job.getAttempts(), job.getMaxAttempts(), e.getMessage());
                reschedule(job, backoff(job.getAttempts()), e.getKind() + ": " + e.getMessage());
            } else {
                giveUp(handler, job, e);
            }
        } catch (RuntimeException e) {
            if (job.getAttempts() < job.getMaxAttempts() && isTransient(e)) {
                log.warn("{} job {} hit a transient error, retrying: {}", job.getJobType(), job.getId(), e.toString());
                reschedule(job, backoff(job.getAttempts()), e.getClass().getSimpleName());
            } else {
                giveUp(handler, job, e);
            }
        }
    }

    private void giveUp(VoiceJobHandler handler, VoiceJob job, Exception e) {
        log.error("{} job {} moved to dead-letter after {} attempt(s): {}", job.getJobType(), job.getId(),
                job.getAttempts(), e.getMessage());
        try {
            handler.onGiveUp(job, e);
        } catch (RuntimeException callbackError) {
            log.error("onGiveUp failed for job {}: {}", job.getId(), callbackError.toString());
        }
        finish(job, VoiceJobStatus.DEAD, describe(e));
    }

    /** Optimistic-lock clashes (a webhook updated the same call meanwhile) are worth another try. */
    private static boolean isTransient(RuntimeException e) {
        return e instanceof org.springframework.dao.OptimisticLockingFailureException
                || e instanceof org.springframework.dao.TransientDataAccessException;
    }

    static Duration backoff(int attempts) {
        long factor = 1L << Math.min(Math.max(attempts - 1, 0), 10);
        var delay = BASE_BACKOFF.multipliedBy(factor);
        return delay.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : delay;
    }

    private void reschedule(VoiceJob job, Duration delay, String note) {
        job.setStatus(VoiceJobStatus.PENDING);
        job.setRunAt(clock.instant().plus(delay));
        job.setLockedUntil(null);
        job.setLastError(truncate(note));
        repository.save(job);
    }

    private void finish(VoiceJob job, VoiceJobStatus status, String error) {
        job.setStatus(status);
        job.setLockedUntil(null);
        job.setLastError(truncate(error));
        repository.save(job);
    }

    private static String describe(Exception e) {
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    private static String truncate(String value) {
        return value == null || value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}

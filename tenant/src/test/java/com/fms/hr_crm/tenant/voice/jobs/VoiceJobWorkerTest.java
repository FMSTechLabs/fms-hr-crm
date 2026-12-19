package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.common.tenant.TenantExecutor;
import com.fms.hr_crm.tenant.voice.config.VoiceCallingProperties;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.provider.ProviderErrorKind;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.repository.VoiceJobRepository;
import com.fms.hr_crm.tenant.voice.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class VoiceJobWorkerTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    private final VoiceCallingProperties properties = new VoiceCallingProperties(60, 60, 180, true, 20, 120, 3);
    private VoiceJobRepository repository;
    private final TenantDirectoryApi tenants = mock(TenantDirectoryApi.class);
    private VoiceJob job;
    private final AtomicReference<Exception> gaveUp = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        repository = mock(VoiceJobRepository.class);
        job = VoiceJob.builder().id(UUID.randomUUID()).tenantId(UUID.randomUUID()).jobType(VoiceJobType.DIAL_CALL)
                .referenceId(UUID.randomUUID()).status(VoiceJobStatus.RUNNING).runAt(clock.instant()).attempts(1).maxAttempts(3).build();
        when(repository.findDueJobIds(any(), any())).thenReturn(List.of(job.getId()));
        when(repository.claim(eq(job.getId()), any(), any())).thenReturn(1);
        when(repository.findById(job.getId())).thenReturn(Optional.of(job));
        when(tenants.listActiveTenantIds()).thenReturn(List.of(job.getTenantId()));
    }

    private VoiceJobWorker worker(Function<VoiceJob, JobOutcome> behaviour) {
        VoiceJobHandler handler = new VoiceJobHandler() {
            public VoiceJobType type() { return VoiceJobType.DIAL_CALL; }
            public JobOutcome handle(VoiceJob j) { return behaviour.apply(j); }
            public void onGiveUp(VoiceJob j, Exception cause) { gaveUp.set(cause); }
        };
        return new VoiceJobWorker(repository, properties, clock, tenants, new TenantExecutor(), List.of(handler));
    }

    @Test
    void jobsRunInsideTheirTenant() {
        var seen = new AtomicReference<UUID>();
        worker(j -> {
            seen.set(TenantContext.currentTenantId().orElse(null));
            return JobOutcome.done();
        }).runDueJobs();
        assertThat(seen.get()).isEqualTo(job.getTenantId());
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void everyActiveTenantIsVisitedAndOneFailingTenantDoesNotStopTheOthers() {
        var broken = UUID.randomUUID();
        when(tenants.listActiveTenantIds()).thenReturn(List.of(broken, job.getTenantId()));
        when(repository.findDueJobIds(any(), any())).thenAnswer(inv -> {
            if (TenantContext.currentTenantId().orElseThrow().equals(broken)) {
                throw new IllegalStateException("schema missing");
            }
            return List.of(job.getId());
        });
        assertThat(worker(j -> JobOutcome.done()).runDueJobs()).isEqualTo(1);
    }

    @Test
    void finishedJobIsMarkedDone() {
        assertThat(worker(j -> JobOutcome.done()).runDueJobs()).isEqualTo(1);
        assertThat(job.getStatus()).isEqualTo(VoiceJobStatus.DONE);
    }

    @Test
    void retryableFailureBacksOff() {
        worker(j -> { throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.UNAVAILABLE, "down"); }).runDueJobs();
        assertThat(job.getStatus()).isEqualTo(VoiceJobStatus.PENDING);
        assertThat(job.getRunAt()).isEqualTo(clock.instant().plus(VoiceJobWorker.BASE_BACKOFF));
        assertThat(gaveUp.get()).isNull();
    }

    @Test
    void lastAttemptOrPermanentFailureGoesToDeadLetter() {
        job.setAttempts(3);
        worker(j -> { throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.UNAVAILABLE, "down"); }).runDueJobs();
        assertThat(job.getStatus()).isEqualTo(VoiceJobStatus.DEAD);
        assertThat(gaveUp.get()).isInstanceOf(ProviderException.class);

        job.setAttempts(1);
        job.setStatus(VoiceJobStatus.RUNNING);
        worker(j -> { throw new ProviderException(ProviderType.BOLNA, ProviderErrorKind.TIMEOUT_UNCERTAIN, "?"); }).runDueJobs();
        assertThat(job.getStatus()).isEqualTo(VoiceJobStatus.DEAD);
    }

    @Test
    void waitingDoesNotUseUpAttempts() {
        worker(j -> JobOutcome.runAgainAfter(Duration.ofSeconds(15), "busy")).runDueJobs();
        assertThat(job.getStatus()).isEqualTo(VoiceJobStatus.PENDING);
        assertThat(job.getAttempts()).isZero();
        assertThat(job.getRunAt()).isEqualTo(clock.instant().plusSeconds(15));
    }

    @Test
    void jobClaimedElsewhereIsSkipped() {
        when(repository.claim(eq(job.getId()), any(), any())).thenReturn(0);
        assertThat(worker(j -> JobOutcome.done()).runDueJobs()).isZero();
        verify(repository, never()).findById(any());
    }

    @Test
    void backoffGrowsAndIsCapped() {
        assertThat(VoiceJobWorker.backoff(1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(VoiceJobWorker.backoff(3)).isEqualTo(Duration.ofSeconds(20));
        assertThat(VoiceJobWorker.backoff(20)).isEqualTo(VoiceJobWorker.MAX_BACKOFF);
    }

    @Test
    void rejectsDuplicateHandlers() {
        VoiceJobHandler a = mock(VoiceJobHandler.class);
        when(a.type()).thenReturn(VoiceJobType.POLL_CALL);
        assertThatThrownBy(() -> new VoiceJobWorker(repository, properties, clock, tenants, new TenantExecutor(), List.of(a, a)))
                .isInstanceOf(IllegalStateException.class);
    }
}

package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.mapper.TenantMapper;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.ProvisioningStatusResponse;
import com.fms.hr_crm.platform.model.dto.RetryProvisioningRequest;
import com.fms.hr_crm.platform.model.entity.ProvisioningRunStatus;
import com.fms.hr_crm.platform.model.entity.ProvisioningStep;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantProvisioningRun;
import com.fms.hr_crm.platform.model.entity.TenantProvisioningStepRecord;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.repository.TenantProvisioningRunRepository;
import com.fms.hr_crm.platform.repository.TenantProvisioningStepRepository;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Provisions tenants as a recorded state machine: the tenant is {@code PROVISIONING} while the
 * {@link ProvisioningStep steps} run in order, each in its own transaction with its completion recorded, then gets its
 * target status. When a step fails the tenant becomes {@code PROVISIONING_FAILED} with the error recorded, and a retry
 * resumes at the first step that has not completed. Nothing is deleted on failure.
 */
@Service
@Slf4j
public class TenantProvisioningService {

    /** A run still IN_PROGRESS after this long is taken to have died (for example with the app) and may be retried. */
    static final Duration STALE_AFTER = Duration.ofMinutes(10);
    private static final int MAX_ERROR_LENGTH = 500;

    private final TenantRepository tenantRepository;
    private final TenantHelper tenantHelper;
    private final TenantMapper tenantMapper;
    private final TenantProvisioningRunRepository runRepository;
    private final TenantProvisioningStepRepository stepRepository;
    private final TenantProvisioningSteps steps;
    private final ApplicationEventPublisher publisher;
    private final TransactionTemplate newTransaction;
    private final io.micrometer.core.instrument.MeterRegistry meters;

    public TenantProvisioningService(TenantRepository tenantRepository, TenantHelper tenantHelper,
                                     TenantMapper tenantMapper, TenantProvisioningRunRepository runRepository,
                                     TenantProvisioningStepRepository stepRepository, TenantProvisioningSteps steps,
                                     ApplicationEventPublisher publisher, PlatformTransactionManager transactionManager,
                                     io.micrometer.core.instrument.MeterRegistry meters) {
        this.meters = meters;
        this.tenantRepository = tenantRepository;
        this.tenantHelper = tenantHelper;
        this.tenantMapper = tenantMapper;
        this.runRepository = runRepository;
        this.stepRepository = stepRepository;
        this.steps = steps;
        this.publisher = publisher;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Saves a new back-office tenant in PROVISIONING with its provisioning run, and commits both. */
    public Tenant register(CreateTenantRequest request) {
        return register(request, NewTenantDetails.backOffice(null, tenant -> { }));
    }

    /** Saves a new tenant in PROVISIONING with its provisioning run, and commits both. */
    public Tenant register(CreateTenantRequest request, NewTenantDetails details) {
        return newTransaction.execute(status -> {
            var tenant = tenantMapper.toTenant(request);
            details.setup().accept(tenant);
            var targetStatus = tenant.getStatus();
            tenant.setStatus(TenantStatus.PROVISIONING);
            tenant = tenantRepository.save(tenant);

            var run = new TenantProvisioningRun();
            run.setTenantId(tenant.getId());
            run.setTargetStatus(targetStatus);
            run.setAdminEmail(request.adminEmail());
            run.setAdminFirstName(request.adminFirstName());
            run.setAdminLastName(request.adminLastName());
            run.setCreatedBy(details.createdBy());
            run.setRegistrationKey(details.registrationKey());
            run.setTimezone(details.timezone());
            run.setCurrency(details.currency());
            runRepository.save(run);
            log.info("Tenant {} ('{}') registered, provisioning to {}", tenant.getId(), tenant.getName(), targetStatus);
            return tenant;
        });
    }

    /**
     * Runs every step that has not completed yet. Never throws for a failing step: the failure is recorded and the
     * tenant left in PROVISIONING_FAILED.
     *
     * @return the tenant's provisioning state afterwards
     */
    public ProvisioningStatusResponse provision(UUID tenantId) {
        var runId = newTransaction.execute(status -> {
            var run = findRun(tenantId);
            run.setStatus(ProvisioningRunStatus.IN_PROGRESS);
            run.setAttempts(run.getAttempts() + 1);
            return runRepository.saveAndFlush(run).getId();
        });

        for (var step : ProvisioningStep.values()) {
            if (completedSteps(runId).contains(step)) {
                continue;
            }
            try {
                runStep(tenantId, runId, step);
            } catch (RuntimeException e) {
                recordFailure(tenantId, step, e);
                return status(tenantId);
            }
        }
        log.info("Tenant {} provisioned", tenantId);
        meters.counter(com.fms.hr_crm.common.observability.MetricNames.PROVISIONING, "result", "success", "step", "none").increment();
        return status(tenantId);
    }

    /**
     * Retries a failed provisioning, or one that died part way. Rejected while a run is in progress or after it
     * succeeded.
     */
    public ProvisioningStatusResponse retry(UUID tenantId, RetryProvisioningRequest request, String actor) {
        var adminEmail = request == null ? null : request.adminEmail();
        newTransaction.executeWithoutResult(status -> {
            var run = findRun(tenantId);
            requireRetryable(run);
            if (run.getAdminUserId() == null && adminEmail != null && !adminEmail.isBlank()) {
                run.setAdminEmail(adminEmail);
                tenantHelper.findOrThrow(tenantId).setAdminEmail(adminEmail);
            }
            var tenant = tenantHelper.findOrThrow(tenantId);
            tenant.setStatus(TenantStatus.PROVISIONING);
            // marks the run as taken now, so a second retry is rejected (optimistic lock on the run)
            run.setStatus(ProvisioningRunStatus.IN_PROGRESS);
            run.setUpdatedAt(LocalDateTime.now());
            runRepository.saveAndFlush(run);
        });
        log.info("Retrying provisioning of tenant {} — actor={}", tenantId, actor);
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor, AuditAction.TENANT_PROVISIONING_RETRIED,
                "Provisioning retried"));
        return provision(tenantId);
    }

    /**
     * Gives a tenant created before provisioning was recorded (step 1.6) a completed provisioning record, so every
     * tenant has one. Does nothing if it has one or is mid-provisioning.
     *
     * @return whether a record was created
     */
    public boolean recordExisting(UUID tenantId) {
        return Boolean.TRUE.equals(newTransaction.execute(status -> {
            if (runRepository.existsByTenantId(tenantId)) {
                return false;
            }
            var tenant = tenantHelper.findOrThrow(tenantId);
            if (tenant.getStatus() == TenantStatus.PROVISIONING || tenant.getStatus() == TenantStatus.PROVISIONING_FAILED) {
                return false;
            }
            var run = new TenantProvisioningRun();
            run.setTenantId(tenantId);
            run.setStatus(ProvisioningRunStatus.SUCCEEDED);
            run.setTargetStatus(tenant.getStatus());
            run.setAdminEmail(tenant.getAdminEmail());
            run.setAdminFirstName("");
            run.setAdminLastName("");
            run.setStartedAt(tenant.getCreatedAt());
            run.setCompletedAt(tenant.getCreatedAt());
            run = runRepository.save(run);
            for (var step : ProvisioningStep.values()) {
                stepRepository.save(new TenantProvisioningStepRecord(run.getId(), step));
            }
            log.info("Recorded provisioning of existing tenant {}", tenantId);
            return true;
        }));
    }

    /** The provisioning record of a sign-up, by the key its page sent. */
    public java.util.Optional<TenantProvisioningRun> findByRegistrationKey(String registrationKey) {
        return runRepository.findByRegistrationKey(registrationKey);
    }

    /** The tenant's provisioning state, for the platform UI. */
    public ProvisioningStatusResponse status(UUID tenantId) {
        var run = findRun(tenantId);
        var tenant = tenantHelper.findOrThrow(tenantId);
        var records = stepRepository.findAllByRunIdOrderByCompletedAtAsc(run.getId()).stream()
                .collect(Collectors.toMap(TenantProvisioningStepRecord::getStep, r -> r, (a, b) -> a));
        var stepViews = Arrays.stream(ProvisioningStep.values())
                .map(step -> {
                    var record = records.get(step);
                    return new ProvisioningStatusResponse.Step(step.name(), record != null,
                            record == null ? null : record.getCompletedAt());
                })
                .toList();
        return new ProvisioningStatusResponse(tenantId, run.getStatus().name(), tenant.getStatus().name(),
                run.getAttempts(), run.getFailedStep() == null ? null : run.getFailedStep().name(), run.getLastError(),
                run.getAdminEmail(), run.getStartedAt(), run.getCompletedAt(), stepViews);
    }

    // ── internals ───────────────────────────────────────────────────────────

    private void runStep(UUID tenantId, UUID runId, ProvisioningStep step) {
        newTransaction.executeWithoutResult(status -> {
            var run = runRepository.findById(runId).orElseThrow();
            var tenant = tenantHelper.findOrThrow(tenantId);
            steps.execute(step, run, tenant);
            stepRepository.save(new TenantProvisioningStepRecord(runId, step));
        });
    }

    private void recordFailure(UUID tenantId, ProvisioningStep step, RuntimeException e) {
        log.error("Provisioning of tenant {} failed at {}: {}", tenantId, step, e.toString());
        meters.counter(com.fms.hr_crm.common.observability.MetricNames.PROVISIONING, "result", "failed", "step", step.name()).increment();
        newTransaction.executeWithoutResult(status -> {
            var run = findRun(tenantId);
            run.setStatus(ProvisioningRunStatus.FAILED);
            run.setFailedStep(step);
            run.setLastError(describe(e));
            tenantHelper.findOrThrow(tenantId).setStatus(TenantStatus.PROVISIONING_FAILED);
        });
    }

    private Set<ProvisioningStep> completedSteps(UUID runId) {
        var done = EnumSet.noneOf(ProvisioningStep.class);
        stepRepository.findAllByRunIdOrderByCompletedAtAsc(runId).forEach(r -> done.add(r.getStep()));
        return done;
    }

    private TenantProvisioningRun findRun(UUID tenantId) {
        return runRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("No provisioning record for tenant: " + tenantId));
    }

    private static void requireRetryable(TenantProvisioningRun run) {
        switch (run.getStatus()) {
            case SUCCEEDED -> throw new IllegalStateException("Tenant is already provisioned");
            case IN_PROGRESS -> {
                if (run.getUpdatedAt().isAfter(LocalDateTime.now().minus(STALE_AFTER))) {
                    throw new IllegalStateException("Provisioning of this tenant is already running");
                }
            }
            case FAILED -> { }
        }
    }

    /** Short, safe description of a failure: exception type and message, never a stack trace or request data. */
    static String describe(Throwable e) {
        var message = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        return message.length() <= MAX_ERROR_LENGTH ? message : message.substring(0, MAX_ERROR_LENGTH);
    }
}

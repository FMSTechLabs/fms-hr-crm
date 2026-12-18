package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.mapper.TenantMapper;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.RetryProvisioningRequest;
import com.fms.hr_crm.platform.model.entity.ProvisioningRunStatus;
import com.fms.hr_crm.platform.model.entity.ProvisioningStep;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import com.fms.hr_crm.platform.model.entity.TenantProvisioningRun;
import com.fms.hr_crm.platform.model.entity.TenantProvisioningStepRecord;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantProvisioningRunRepository;
import com.fms.hr_crm.platform.repository.TenantProvisioningStepRepository;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class TenantProvisioningServiceTest {

    private final TenantRepository tenants = mock(TenantRepository.class);
    private final TenantHelper helper = mock(TenantHelper.class);
    private final TenantMapper mapper = mock(TenantMapper.class);
    private final TenantProvisioningRunRepository runs = mock(TenantProvisioningRunRepository.class);
    private final TenantProvisioningStepRepository stepRecords = mock(TenantProvisioningStepRepository.class);
    private final TenantProvisioningSteps steps = mock(TenantProvisioningSteps.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final TenantProvisioningService service = new TenantProvisioningService(tenants, helper, mapper, runs,
            stepRecords, steps, publisher, mock(PlatformTransactionManager.class));

    private final Tenant tenant = new Tenant();
    private final TenantProvisioningRun run = new TenantProvisioningRun();
    private final List<TenantProvisioningStepRecord> recorded = new ArrayList<>();

    @BeforeEach
    void setUp() {
        tenant.setId(UUID.randomUUID());
        tenant.setName("Acme");
        tenant.setStatus(TenantStatus.PROVISIONING);
        run.setId(UUID.randomUUID());
        run.setTenantId(tenant.getId());
        run.setTargetStatus(TenantStatus.TRIAL);
        run.setAdminEmail("admin@acme.local");
        when(helper.findOrThrow(tenant.getId())).thenReturn(tenant);
        when(runs.findByTenantId(tenant.getId())).thenReturn(Optional.of(run));
        when(runs.findById(run.getId())).thenReturn(Optional.of(run));
        when(runs.saveAndFlush(run)).thenReturn(run);
        when(stepRecords.findAllByRunIdOrderByCompletedAtAsc(run.getId())).thenAnswer(i -> List.copyOf(recorded));
        when(stepRecords.save(any())).thenAnswer(i -> {
            recorded.add(i.getArgument(0));
            return i.getArgument(0);
        });
    }

    @Test
    void registerSavesTheTenantInProvisioningAndRemembersItsTargetStatus() {
        var request = new CreateTenantRequest("Acme", TenantPlan.STARTER, "admin@acme.local", "Asha", "A", "Password1!");
        var fresh = new Tenant();
        fresh.setStatus(TenantStatus.TRIAL);
        when(mapper.toTenant(request)).thenReturn(fresh);
        when(tenants.save(fresh)).thenReturn(tenant);

        service.register(request);

        assertThat(fresh.getStatus()).isEqualTo(TenantStatus.PROVISIONING);
        verify(runs).save(argThat(r -> r.getTargetStatus() == TenantStatus.TRIAL
                && r.getTenantId().equals(tenant.getId()) && "admin@acme.local".equals(r.getAdminEmail())));
    }

    @Test
    void provisionRunsEveryStepInOrderAndRecordsEach() {
        var result = service.provision(tenant.getId(), "Password1!");

        var order = inOrder(steps);
        for (var step : ProvisioningStep.values()) {
            order.verify(steps).execute(step, run, tenant, "Password1!");
        }
        assertThat(recorded).extracting(TenantProvisioningStepRecord::getStep).containsExactly(ProvisioningStep.values());
        assertThat(run.getAttempts()).isEqualTo(1);
        assertThat(result.steps()).allMatch(s -> s.completed());
    }

    @Test
    void provisionSkipsStepsThatAlreadyCompleted() {
        recorded.add(new TenantProvisioningStepRecord(run.getId(), ProvisioningStep.CREATE_SCHEMA));

        service.provision(tenant.getId(), "Password1!");

        verify(steps, never()).execute(eq(ProvisioningStep.CREATE_SCHEMA), any(), any(), any());
        verify(steps).execute(ProvisioningStep.ACTIVATE, run, tenant, "Password1!");
    }

    @Test
    void aFailingStepIsRecordedAndStopsTheRun() {
        doThrow(new IllegalStateException("Email already registered"))
                .when(steps).execute(eq(ProvisioningStep.CREATE_ADMIN_LOGIN), any(), any(), any());

        var result = service.provision(tenant.getId(), "Password1!");

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.PROVISIONING_FAILED);
        assertThat(run.getStatus()).isEqualTo(ProvisioningRunStatus.FAILED);
        assertThat(run.getFailedStep()).isEqualTo(ProvisioningStep.CREATE_ADMIN_LOGIN);
        assertThat(run.getLastError()).isEqualTo("IllegalStateException: Email already registered");
        assertThat(result.failedStep()).isEqualTo("CREATE_ADMIN_LOGIN");
        verify(steps, never()).execute(eq(ProvisioningStep.CREATE_ADMIN_PROFILE), any(), any(), any());
    }

    @Test
    void retryWithoutTheLoginNeedsThePassword() {
        run.setStatus(ProvisioningRunStatus.FAILED);
        assertThatThrownBy(() -> service.retry(tenant.getId(), new RetryProvisioningRequest(null, null), "owner"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("adminPassword");
        verifyNoInteractions(steps);
    }

    @Test
    void retryMayReplaceTheAdminEmailAndResumes() {
        run.setStatus(ProvisioningRunStatus.FAILED);
        recorded.add(new TenantProvisioningStepRecord(run.getId(), ProvisioningStep.CREATE_SCHEMA));

        service.retry(tenant.getId(), new RetryProvisioningRequest("new@acme.local", "Password1!"), "owner");

        assertThat(run.getAdminEmail()).isEqualTo("new@acme.local");
        assertThat(tenant.getAdminEmail()).isEqualTo("new@acme.local");
        verify(steps).execute(ProvisioningStep.CREATE_ADMIN_LOGIN, run, tenant, "Password1!");
        verify(publisher).publishEvent(any(com.fms.hr_crm.platform.event.PlatformAuditEvent.class));
    }

    @Test
    void retryOnceTheLoginExistsNeedsNoPassword() {
        run.setStatus(ProvisioningRunStatus.FAILED);
        run.setAdminUserId(UUID.randomUUID());

        service.retry(tenant.getId(), null, "owner");

        verify(steps).execute(ProvisioningStep.ACTIVATE, run, tenant, null);
    }

    @Test
    void retryIsRejectedWhenProvisionedOrStillRunning() {
        run.setStatus(ProvisioningRunStatus.SUCCEEDED);
        assertThatThrownBy(() -> service.retry(tenant.getId(), null, "owner")).isInstanceOf(IllegalStateException.class);

        run.setStatus(ProvisioningRunStatus.IN_PROGRESS);
        run.setUpdatedAt(LocalDateTime.now());
        assertThatThrownBy(() -> service.retry(tenant.getId(), null, "owner")).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(steps);
    }

    @Test
    void aRunThatDiedPartWayMayBeRetried() {
        run.setStatus(ProvisioningRunStatus.IN_PROGRESS);
        run.setAdminUserId(UUID.randomUUID());
        run.setUpdatedAt(LocalDateTime.now().minus(TenantProvisioningService.STALE_AFTER).minusMinutes(1));

        service.retry(tenant.getId(), null, "owner");

        verify(steps).execute(ProvisioningStep.ACTIVATE, run, tenant, null);
    }

    @Test
    void statusListsEveryStepAndWhetherTheLoginStillNeedsAPassword() {
        recorded.add(new TenantProvisioningStepRecord(run.getId(), ProvisioningStep.CREATE_SCHEMA));

        var status = service.status(tenant.getId());

        assertThat(status.steps()).extracting(s -> s.step()).containsExactly(
                "CREATE_SCHEMA", "CREATE_ADMIN_LOGIN", "CREATE_ADMIN_PROFILE", "ACTIVATE");
        assertThat(status.steps().get(0).completed()).isTrue();
        assertThat(status.steps().get(1).completed()).isFalse();
        assertThat(status.needsAdminPassword()).isTrue();
        assertThat(status.tenantStatus()).isEqualTo("PROVISIONING");
    }

    @Test
    void errorDescriptionsAreShort() {
        assertThat(TenantProvisioningService.describe(new RuntimeException("x".repeat(900)))).hasSize(500);
        assertThat(TenantProvisioningService.describe(new IllegalStateException())).isEqualTo("IllegalStateException");
    }

    @Test
    void anExistingTenantGetsACompletedRecordOnce() {
        tenant.setStatus(TenantStatus.ACTIVE);
        tenant.setAdminEmail("old@acme.local");
        when(runs.existsByTenantId(tenant.getId())).thenReturn(false);
        when(runs.save(any())).thenAnswer(i -> {
            TenantProvisioningRun saved = i.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        assertThat(service.recordExisting(tenant.getId())).isTrue();

        verify(runs).save(argThat(r -> r.getStatus() == ProvisioningRunStatus.SUCCEEDED
                && r.getTargetStatus() == TenantStatus.ACTIVE && "old@acme.local".equals(r.getAdminEmail())));
        assertThat(recorded).hasSize(ProvisioningStep.values().length);

        when(runs.existsByTenantId(tenant.getId())).thenReturn(true);
        assertThat(service.recordExisting(tenant.getId())).isFalse();
    }

    @Test
    void aTenantBeingProvisionedIsNotBackfilled() {
        when(runs.existsByTenantId(tenant.getId())).thenReturn(false);
        assertThat(service.recordExisting(tenant.getId())).isFalse();
        verify(runs, never()).save(any());
    }
}

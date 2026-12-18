package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.tenant.TenantSetupApi;
import com.fms.hr_crm.common.event.TenantStatusChangedEvent;
import com.fms.hr_crm.platform.model.entity.ProvisioningRunStatus;
import com.fms.hr_crm.platform.model.entity.ProvisioningStep;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantProvisioningRun;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TenantProvisioningStepsTest {

    private final TenantSchemaService schemas = mock(TenantSchemaService.class);
    private final AuthProvisionService auth = mock(AuthProvisionService.class);
    private final TenantUserProvisionService profiles = mock(TenantUserProvisionService.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final TenantSetupApi setup = mock(TenantSetupApi.class);
    private final TenantProvisioningSteps steps = new TenantProvisioningSteps(schemas, auth, profiles, setup, publisher);

    private final Tenant tenant = tenant();
    private final TenantProvisioningRun run = run();

    @Test
    void schemaStepCreatesTheTenantSchema() {
        steps.execute(ProvisioningStep.CREATE_SCHEMA, run, tenant);
        verify(schemas).createSchema(tenant.getId());
    }

    @Test
    void loginStepInvitesTheAdminAndRemembersTheirId() {
        var userId = UUID.randomUUID();
        run.setCreatedBy("staff@platform.local");
        when(auth.inviteFirstAdmin(tenant.getId(), "admin@acme.local", "Asha", "A", "staff@platform.local"))
                .thenReturn(userId);

        steps.execute(ProvisioningStep.CREATE_ADMIN_LOGIN, run, tenant);

        assertThat(run.getAdminUserId()).isEqualTo(userId);
    }

    @Test
    void loginStepIsSkippedOnceTheLoginExists() {
        run.setAdminUserId(UUID.randomUUID());
        steps.execute(ProvisioningStep.CREATE_ADMIN_LOGIN, run, tenant);
        verifyNoInteractions(auth);
    }

    @Test
    void profileStepCreatesTheAdminProfile() {
        run.setAdminUserId(UUID.randomUUID());
        steps.execute(ProvisioningStep.CREATE_ADMIN_PROFILE, run, tenant);
        verify(profiles).createAdminProfile(tenant.getId(), run.getAdminUserId(), "admin@acme.local", "Asha", "A");
    }

    @Test
    void defaultsStepCreatesTheStartingCompanySettings() {
        run.setTimezone("Asia/Kolkata");
        run.setCurrency("INR");
        steps.execute(ProvisioningStep.INITIALIZE_DEFAULTS, run, tenant);
        verify(setup).applyDefaults(new TenantSetupApi.TenantDefaults(tenant.getId(), "Acme", "Asia/Kolkata", "INR"));
    }

    @Test
    void activateGivesTheTargetStatusAndCompletesTheRun() {
        run.setLastError("old");
        steps.execute(ProvisioningStep.ACTIVATE, run, tenant);

        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.TRIAL);
        assertThat(tenant.getUserCount()).isEqualTo(1);
        assertThat(run.getStatus()).isEqualTo(ProvisioningRunStatus.SUCCEEDED);
        assertThat(run.getLastError()).isNull();
        assertThat(run.getCompletedAt()).isNotNull();
        verify(publisher).publishEvent(new TenantStatusChangedEvent(tenant.getId(), "TRIAL"));
    }

    private static Tenant tenant() {
        var t = new Tenant();
        t.setId(UUID.randomUUID());
        t.setName("Acme");
        t.setStatus(TenantStatus.PROVISIONING);
        return t;
    }

    private TenantProvisioningRun run() {
        var r = new TenantProvisioningRun();
        r.setTenantId(tenant.getId());
        r.setTargetStatus(TenantStatus.TRIAL);
        r.setAdminEmail("admin@acme.local");
        r.setAdminFirstName("Asha");
        r.setAdminLastName("A");
        return r;
    }
}

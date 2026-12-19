package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.tenant.TenantSetupApi;
import com.fms.hr_crm.common.event.TenantStatusChangedEvent;
import com.fms.hr_crm.platform.model.entity.ProvisioningRunStatus;
import com.fms.hr_crm.platform.model.entity.ProvisioningStep;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantProvisioningRun;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * The work of each {@link ProvisioningStep}. Every step is idempotent: the schema step migrates an existing schema
 * again, the profile step skips a profile that exists, and the login step runs only until its user id is recorded.
 * Callers run each step in a transaction and record its completion in the same one.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantProvisioningSteps {

    private final TenantSchemaService tenantSchemaService;
    private final AuthProvisionService authProvisionService;
    private final TenantUserProvisionService tenantUserProvisionService;
    private final TenantSetupApi tenantSetupApi;
    private final ApplicationEventPublisher publisher;

    /** Runs one step. */
    public void execute(ProvisioningStep step, TenantProvisioningRun run, Tenant tenant) {
        log.info("Provisioning tenant {}: {}", tenant.getId(), step);
        switch (step) {
            case CREATE_SCHEMA -> tenantSchemaService.createSchema(tenant.getId());
            case CREATE_ADMIN_LOGIN -> inviteAdmin(run, tenant);
            case CREATE_ADMIN_PROFILE -> tenantUserProvisionService.createAdminProfile(tenant.getId(),
                    run.getAdminUserId(), run.getAdminEmail(), run.getAdminFirstName(), run.getAdminLastName());
            case INITIALIZE_DEFAULTS -> tenantSetupApi.applyDefaults(new TenantSetupApi.TenantDefaults(
                    tenant.getId(), tenant.getName(), run.getTimezone(), run.getCurrency()));
            case ACTIVATE -> activate(run, tenant);
        }
    }

    /** Creates the first admin's login as an invitation: they choose their own password from the emailed link. */
    private void inviteAdmin(TenantProvisioningRun run, Tenant tenant) {
        if (run.getAdminUserId() != null) {
            return;
        }
        var userId = authProvisionService.inviteFirstAdmin(tenant.getId(), run.getAdminEmail(),
                run.getAdminFirstName(), run.getAdminLastName(), run.getCreatedBy());
        if (userId == null) {
            throw new IllegalStateException("Auth did not return the new admin's user id");
        }
        run.setAdminUserId(userId);
    }

    private void activate(TenantProvisioningRun run, Tenant tenant) {
        tenant.setStatus(run.getTargetStatus());
        tenant.setUserCount(Math.max(1, tenant.getUserCount()));
        run.setStatus(ProvisioningRunStatus.SUCCEEDED);
        run.setFailedStep(null);
        run.setLastError(null);
        run.setCompletedAt(LocalDateTime.now());
        // clears any cached "tenant not usable" answer of the access check
        publisher.publishEvent(new TenantStatusChangedEvent(tenant.getId(), tenant.getStatus().name()));
    }
}

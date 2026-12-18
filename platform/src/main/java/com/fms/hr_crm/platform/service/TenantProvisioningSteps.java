package com.fms.hr_crm.platform.service;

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
    private final ApplicationEventPublisher publisher;

    /**
     * Runs one step.
     *
     * @param adminPassword the first admin's password; only {@link ProvisioningStep#CREATE_ADMIN_LOGIN} needs it
     */
    public void execute(ProvisioningStep step, TenantProvisioningRun run, Tenant tenant, String adminPassword) {
        log.info("Provisioning tenant {}: {}", tenant.getId(), step);
        switch (step) {
            case CREATE_SCHEMA -> tenantSchemaService.createSchema(tenant.getId());
            case CREATE_ADMIN_LOGIN -> createAdminLogin(run, tenant, adminPassword);
            case CREATE_ADMIN_PROFILE -> tenantUserProvisionService.createAdminProfile(tenant.getId(),
                    run.getAdminUserId(), run.getAdminEmail(), run.getAdminFirstName(), run.getAdminLastName());
            case ACTIVATE -> activate(run, tenant);
        }
    }

    private void createAdminLogin(TenantProvisioningRun run, Tenant tenant, String adminPassword) {
        if (run.getAdminUserId() != null) {
            return;
        }
        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalArgumentException("The first admin's password is needed to create their login");
        }
        var userId = authProvisionService.createFirstAdmin(tenant.getId(), tenant.getName(), run.getAdminEmail(),
                adminPassword, run.getAdminFirstName(), run.getAdminLastName());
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

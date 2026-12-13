package com.fms.hr_crm.tenant.api;

import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.api.tenant.TenantUserApi;
import com.fms.hr_crm.tenant.service.UserManagementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * In-process implementation of {@link TenantUserApi}: the platform module creates the tenant
 * profile of admins it provisions.
 * <p>
 * Runs in its own transaction: the platform side treats this step as best effort, so a failure
 * here must not mark the platform's transaction (the new tenant and its login) for rollback.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantUserApiAdapter implements TenantUserApi {

    private final UserManagementService userManagementService;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void provisionTenantUser(ProvisionTenantUserRequest request) {
        log.info("Module call: tenant profile for {} in tenant {}", request.email(), request.tenantId());
        userManagementService.provisionExistingUser(request);
    }
}

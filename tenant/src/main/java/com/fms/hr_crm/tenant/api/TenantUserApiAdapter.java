package com.fms.hr_crm.tenant.api;

import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.api.tenant.TenantUserApi;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.tenant.service.UserManagementService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * In-process implementation of {@link TenantUserApi}: the platform module creates the tenant
 * profile of admins it provisions.
 * <p>
 * The caller (a platform admin) has no tenant, so the work runs as the request's tenant, in its own new transaction:
 * a new transaction opens a new connection pointed at that tenant's schema, and a failure here must not mark the
 * platform's transaction (the new tenant and its login) for rollback, since the platform side treats it as best effort.
 */
@Service
@Slf4j
public class TenantUserApiAdapter implements TenantUserApi {

    private final UserManagementService userManagementService;
    private final TransactionTemplate newTransaction;

    public TenantUserApiAdapter(UserManagementService userManagementService, PlatformTransactionManager transactions) {
        this.userManagementService = userManagementService;
        this.newTransaction = new TransactionTemplate(transactions);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void provisionTenantUser(ProvisionTenantUserRequest request) {
        log.info("Module call: tenant profile for {} in tenant {}", request.email(), request.tenantId());
        TenantContext.runAs(request.tenantId(), () -> newTransaction.executeWithoutResult(
                status -> userManagementService.provisionExistingUser(request)));
    }
}

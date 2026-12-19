package com.fms.hr_crm.tenant.api;

import com.fms.hr_crm.common.api.tenant.TenantUsage;
import com.fms.hr_crm.common.api.tenant.TenantUsageApi;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.tenant.billing.TenantUsageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

/**
 * In-process {@link TenantUsageApi}: the platform's daily metering asks for each tenant's usage. The count runs as
 * that tenant, in a new read-only transaction, so its connection points at the tenant's schema.
 */
@Service
@Slf4j
public class TenantUsageApiAdapter implements TenantUsageApi {

    private final TenantUsageService usageService;
    private final TransactionTemplate newTransaction;

    public TenantUsageApiAdapter(TenantUsageService usageService, PlatformTransactionManager transactions) {
        this.usageService = usageService;
        this.newTransaction = new TransactionTemplate(transactions);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.newTransaction.setReadOnly(true);
    }

    @Override
    public TenantUsage usage(UUID tenantId) {
        log.debug("Module call: usage of tenant {}", tenantId);
        return TenantContext.callAs(tenantId, () -> newTransaction.execute(status -> usageService.usage(tenantId)));
    }
}

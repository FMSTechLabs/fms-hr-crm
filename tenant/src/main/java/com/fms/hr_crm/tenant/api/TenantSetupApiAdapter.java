package com.fms.hr_crm.tenant.api;

import com.fms.hr_crm.common.api.tenant.TenantSetupApi;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.tenant.service.CompanySettingsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Writes a new tenant's starting data into its own schema, in a transaction of its own. */
@Service
@Slf4j
public class TenantSetupApiAdapter implements TenantSetupApi {

    private final CompanySettingsService companySettingsService;
    private final TransactionTemplate newTransaction;

    public TenantSetupApiAdapter(CompanySettingsService companySettingsService, PlatformTransactionManager transactions) {
        this.companySettingsService = companySettingsService;
        this.newTransaction = new TransactionTemplate(transactions);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void applyDefaults(TenantDefaults defaults) {
        log.info("Module call: starting data for tenant {}", defaults.tenantId());
        TenantContext.runAs(defaults.tenantId(), () -> newTransaction.executeWithoutResult(status ->
                companySettingsService.applyDefaults(defaults.tenantId(), defaults.companyName(),
                        defaults.timezone(), defaults.currency())));
    }
}

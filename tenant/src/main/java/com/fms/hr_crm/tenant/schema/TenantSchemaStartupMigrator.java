package com.fms.hr_crm.tenant.schema;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Brings every tenant's schema up to date when the app starts, so a release that adds a tenant table reaches all
 * tenants. One tenant failing is logged and does not stop the others; that tenant's requests fail until it is fixed.
 */
@Component
@Order(50)
@RequiredArgsConstructor
@Slf4j
public class TenantSchemaStartupMigrator implements ApplicationRunner {

    private final TenantDirectoryApi tenantDirectoryApi;
    private final TenantSchemaMigrator migrator;

    @Override
    public void run(ApplicationArguments args) {
        var tenants = tenantDirectoryApi.listTenantIds();
        int failed = 0;
        for (var tenantId : tenants) {
            try {
                migrator.migrate(tenantId);
            } catch (RuntimeException e) {
                failed++;
                log.error("Schema of tenant {} could not be migrated: {}", tenantId, e.getMessage(), e);
            }
        }
        log.info("Tenant schemas checked: {} tenant(s), {} failed", tenants.size(), failed);
    }
}

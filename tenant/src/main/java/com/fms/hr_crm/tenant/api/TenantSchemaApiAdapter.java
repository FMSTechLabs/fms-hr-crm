package com.fms.hr_crm.tenant.api;

import com.fms.hr_crm.common.api.tenant.TenantSchemaApi;
import com.fms.hr_crm.tenant.schema.TenantSchemaMigrator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** In-process implementation of {@link TenantSchemaApi}: platform provisions a new tenant's schema. */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantSchemaApiAdapter implements TenantSchemaApi {

    private final TenantSchemaMigrator migrator;

    @Override
    public void provisionSchema(UUID tenantId) {
        log.info("Module call: provision schema of tenant {}", tenantId);
        migrator.migrate(tenantId);
    }
}

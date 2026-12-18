package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.UUID;

/**
 * Creates a tenant's own database schema. For now the schema is empty: tenant tables move into it with per-tenant
 * migrations (Phase 1.5) and provisioning (1.6). Creating it is idempotent, so retries are safe.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantSchemaService {

    private final DataSource dataSource;

    /** Creates the tenant's schema if missing and returns its name. */
    public String createSchema(UUID tenantId) {
        var schema = TenantSchemas.forTenant(tenantId);
        SchemaAwareLiquibaseFactory.ensureSchemaExists(dataSource, schema);
        log.info("Schema {} ready for tenant {}", schema, tenantId);
        return schema;
    }
}

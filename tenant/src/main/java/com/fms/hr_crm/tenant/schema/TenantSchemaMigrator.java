package com.fms.hr_crm.tenant.schema;

import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import com.fms.hr_crm.tenant.TenantSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.UUID;

/**
 * Creates a tenant's schema and runs the tenant changelog in it, so every tenant has the same tables in its own
 * schema. Liquibase keeps its history and its lock table inside that schema, so two instances or two calls for the
 * same tenant never run the same change twice, and a failed run is retried from where it stopped.
 */
@Service
@Slf4j
public class TenantSchemaMigrator {

    private final DataSource dataSource;
    private final ResourceLoader resourceLoader;
    private final boolean enabled;

    public TenantSchemaMigrator(DataSource dataSource, ResourceLoader resourceLoader,
                                @Value("${spring.liquibase.enabled:true}") boolean enabled) {
        this.dataSource = dataSource;
        this.resourceLoader = resourceLoader;
        this.enabled = enabled;
    }

    /** Creates the schema if missing, brings it up to date, and returns its name. */
    public String migrate(UUID tenantId) {
        var schema = TenantSchemas.forTenant(tenantId);
        if (!enabled) {
            log.info("Liquibase is disabled; schema {} not migrated", schema);
            return schema;
        }
        var liquibase = SchemaAwareLiquibaseFactory.create(dataSource, TenantSchema.CHANGELOG, true, schema);
        liquibase.setResourceLoader(resourceLoader);
        try {
            liquibase.afterPropertiesSet();
        } catch (Exception e) {
            throw new IllegalStateException("Migrating schema " + schema + " of tenant " + tenantId + " failed", e);
        }
        log.info("Schema {} of tenant {} is up to date", schema, tenantId);
        return schema;
    }
}

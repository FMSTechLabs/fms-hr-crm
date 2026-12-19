package com.fms.hr_crm.tenant.schema;

import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import com.fms.hr_crm.common.tenant.TenantChangelog;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.List;
import java.util.UUID;

/**
 * Creates a tenant's schema and runs every module's per-tenant changelog ({@link TenantChangelog} beans, in order) in
 * it, so every tenant has the same tables in its own schema. Liquibase keeps its history and its lock table inside that schema, so two instances or two calls for the
 * same tenant never run the same change twice, and a failed run is retried from where it stopped.
 */
@Service
@Slf4j
public class TenantSchemaMigrator {

    private final DataSource dataSource;
    private final ResourceLoader resourceLoader;
    private final List<TenantChangelog> changelogs;
    private final boolean enabled;

    public TenantSchemaMigrator(DataSource dataSource, ResourceLoader resourceLoader, List<TenantChangelog> changelogs,
                                @Value("${spring.liquibase.enabled:true}") boolean enabled) {
        this.dataSource = dataSource;
        this.resourceLoader = resourceLoader;
        this.changelogs = List.copyOf(changelogs);
        this.enabled = enabled;
    }

    /** Creates the schema if missing, brings it up to date, and returns its name. */
    public String migrate(UUID tenantId) {
        var schema = TenantSchemas.forTenant(tenantId);
        if (!enabled) {
            log.info("Liquibase is disabled; schema {} not migrated", schema);
            return schema;
        }
        for (var changelog : changelogs) {
            var liquibase = SchemaAwareLiquibaseFactory.create(dataSource, changelog.changelog(), true, schema);
            liquibase.setResourceLoader(resourceLoader);
            try {
                liquibase.afterPropertiesSet();
            } catch (Exception e) {
                throw new IllegalStateException("Migrating " + changelog.module() + " tables in schema " + schema
                        + " of tenant " + tenantId + " failed", e);
            }
        }
        log.info("Schema {} of tenant {} is up to date", schema, tenantId);
        return schema;
    }
}

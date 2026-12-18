package com.fms.hr_crm.tenant.config;

import com.fms.hr_crm.common.tenant.TenantChangelog;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import org.springframework.core.annotation.Order;
import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import com.fms.hr_crm.tenant.TenantSchema;
import liquibase.integration.spring.SpringLiquibase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Runs this module's changelog in its own schema. Registering a {@link SpringLiquibase} by hand
 * makes Spring Boot's Liquibase auto-configuration back off; every module adds one of these.
 */
@Configuration
public class LiquibaseConfig {

    @Bean
    public SpringLiquibase tenantLiquibase(DataSource dataSource,
                                        @Value("${spring.liquibase.enabled:true}") boolean enabled) {
        // empty reference copy of the per-tenant tables (Hibernate validates entities against it); tenants get theirs
        // from TenantSchemaMigrator. The old tables in the shared "tenant" schema are retired: no longer migrated.
        return SchemaAwareLiquibaseFactory.create(dataSource, TenantSchema.CHANGELOG, enabled, TenantSchemas.REFERENCE);
    }

    /** This module's per-tenant tables, run in every tenant schema first (other modules' tables may follow). */
    @Bean
    @Order(0)
    public TenantChangelog tenantModuleTenantChangelog() {
        return new TenantChangelog("tenant", TenantSchema.CHANGELOG);
    }

    @Bean
    public SpringLiquibase tenantSharedLiquibase(DataSource dataSource,
                                                 @Value("${spring.liquibase.enabled:true}") boolean enabled) {
        return SchemaAwareLiquibaseFactory.create(dataSource, TenantSchema.SHARED_CHANGELOG, enabled, TenantSchema.NAME);
    }
}

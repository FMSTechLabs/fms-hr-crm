package com.fms.hr_crm.tenant.config;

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
        // reference copy of the per-tenant tables (Hibernate validates entities against it); tenants get theirs
        // from TenantSchemaMigrator
        return SchemaAwareLiquibaseFactory.create(dataSource, TenantSchema.CHANGELOG, enabled, TenantSchema.NAME);
    }

    @Bean
    public SpringLiquibase tenantSharedLiquibase(DataSource dataSource,
                                                 @Value("${spring.liquibase.enabled:true}") boolean enabled) {
        return SchemaAwareLiquibaseFactory.create(dataSource, TenantSchema.SHARED_CHANGELOG, enabled, TenantSchema.NAME);
    }
}

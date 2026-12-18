package com.fms.hr_crm.lead.config;

import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import com.fms.hr_crm.common.tenant.TenantChangelog;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import org.springframework.core.annotation.Order;
import com.fms.hr_crm.lead.LeadSchema;
import liquibase.integration.spring.SpringLiquibase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * The lead module's tables live in each tenant's schema: it registers its per-tenant changelog (run by the tenant
 * module in every tenant schema) and puts a reference copy in the reference schema for Hibernate's validation.
 * Registering a {@link SpringLiquibase} by hand makes Spring Boot's Liquibase auto-configuration back off.
 */
@Configuration
public class LiquibaseConfig {

    @Bean
    @Order(10)
    public TenantChangelog leadModuleTenantChangelog() {
        return new TenantChangelog("lead", LeadSchema.TENANT_CHANGELOG);
    }

    @Bean
    public SpringLiquibase leadLiquibase(DataSource dataSource,
                                         @Value("${spring.liquibase.enabled:true}") boolean enabled) {
        return SchemaAwareLiquibaseFactory.create(dataSource, LeadSchema.TENANT_CHANGELOG, enabled, TenantSchemas.REFERENCE);
    }
}

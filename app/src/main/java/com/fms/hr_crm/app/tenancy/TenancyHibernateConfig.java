package com.fms.hr_crm.app.tenancy;

import lombok.extern.slf4j.Slf4j;
import org.hibernate.cfg.AvailableSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/** Turns on Hibernate schema-per-tenant over the shared data source (see docs/SAAS_ARCHITECTURE.md §3). */
@Configuration
@Slf4j
public class TenancyHibernateConfig {

    @Bean
    SchemaPerTenantConnectionProvider schemaPerTenantConnectionProvider(
            DataSource dataSource, @Value("${app.tenancy.reference-schema:tenant}") String referenceSchema) {
        return new SchemaPerTenantConnectionProvider(dataSource, referenceSchema);
    }

    @Bean
    CurrentTenantSchemaResolver currentTenantSchemaResolver() {
        return new CurrentTenantSchemaResolver();
    }

    @Bean
    HibernatePropertiesCustomizer schemaPerTenantHibernateProperties(SchemaPerTenantConnectionProvider provider,
                                                                     CurrentTenantSchemaResolver resolver) {
        log.info("Hibernate schema-per-tenant enabled");
        return properties -> {
            properties.put(AvailableSettings.MULTI_TENANT_CONNECTION_PROVIDER, provider);
            properties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, resolver);
        };
    }
}

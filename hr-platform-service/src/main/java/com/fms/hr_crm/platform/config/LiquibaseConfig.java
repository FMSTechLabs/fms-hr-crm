package com.fms.hr_crm.platform.config;

import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import liquibase.integration.spring.SpringLiquibase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Manual Liquibase bean so Spring Boot's auto-configuration backs off.
 * On Postgres profiles {@code app.db.schema} names this service's own schema.
 */
@Configuration
public class LiquibaseConfig {

    @Bean
    public SpringLiquibase liquibase(
            DataSource dataSource,
            @Value("${spring.liquibase.change-log:classpath:db/changelog/db.changelog-master.xml}") String changeLog,
            @Value("${spring.liquibase.enabled:true}") boolean enabled,
            @Value("${app.db.schema:}") String schema) {
        return SchemaAwareLiquibaseFactory.create(dataSource, changeLog, enabled, schema);
    }
}

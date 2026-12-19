package com.fms.hr_crm.notification.config;

import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import com.fms.hr_crm.notification.NotificationSchema;
import liquibase.integration.spring.SpringLiquibase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/** Runs this module's changelog in its own schema (see the other modules' LiquibaseConfig). */
@Configuration
public class LiquibaseConfig {

    @Bean
    public SpringLiquibase notificationLiquibase(DataSource dataSource,
                                                 @Value("${spring.liquibase.enabled:true}") boolean enabled) {
        return SchemaAwareLiquibaseFactory.create(dataSource, NotificationSchema.CHANGELOG, enabled, NotificationSchema.NAME);
    }
}

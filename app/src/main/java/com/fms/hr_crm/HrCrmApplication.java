package com.fms.hr_crm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.FullyQualifiedAnnotationBeanNameGenerator;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * The single HR CRM application. It sits in the root package so component, entity and repository
 * scanning pick up every module (auth, platform, tenant) from their own Maven jars.
 * <p>
 * Modules may reuse class names (each has its own SecurityConfig, LiquibaseConfig, DashboardService,
 * LeadRepository...), so beans and repositories are named by their fully qualified class name.
 */
@SpringBootApplication(nameGenerator = FullyQualifiedAnnotationBeanNameGenerator.class)
@EnableJpaRepositories(basePackages = "com.fms.hr_crm", nameGenerator = FullyQualifiedAnnotationBeanNameGenerator.class)
@EnableJpaAuditing
// Feign is only for outside APIs (Bolna); modules talk to each other through the interfaces in common.api
@EnableFeignClients(basePackages = {"com.fms.hr_crm.tenant.voice.provider", "com.fms.hr_crm.tenant.documents.storage"})
public class HrCrmApplication {

    public static void main(String[] args) {
        SpringApplication.run(HrCrmApplication.class, args);
    }
}

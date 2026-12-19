package com.fms.hr_crm.platform.init;

import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.TenantProvisioningService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * At start-up, gives tenants created before provisioning was recorded (SaaS step 1.6) a completed provisioning
 * record. Idempotent; one failing tenant does not stop the others. Runs after every tenant schema was migrated.
 */
@Component
@Order(60)
@RequiredArgsConstructor
@Slf4j
public class ProvisioningRecordBackfill implements ApplicationRunner {

    private final TenantRepository tenantRepository;
    private final TenantProvisioningService provisioningService;

    @Override
    public void run(ApplicationArguments args) {
        var recorded = 0;
        for (var tenant : tenantRepository.findAll()) {
            try {
                if (provisioningService.recordExisting(tenant.getId())) {
                    recorded++;
                }
            } catch (RuntimeException e) {
                log.error("Could not record provisioning of tenant {}: {}", tenant.getId(), e.getMessage());
            }
        }
        if (recorded > 0) {
            log.info("Recorded provisioning of {} existing tenant(s)", recorded);
        }
    }
}

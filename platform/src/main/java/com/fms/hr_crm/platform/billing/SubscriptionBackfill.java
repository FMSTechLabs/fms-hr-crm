package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** At start-up, gives every tenant created before subscriptions existed its subscription row. */
@Component
@Order(20)
@RequiredArgsConstructor
@Slf4j
public class SubscriptionBackfill implements ApplicationRunner {

    private final TenantRepository tenantRepository;
    private final SubscriptionLifecycle lifecycle;

    @Override
    public void run(ApplicationArguments args) {
        var recorded = 0;
        for (var tenant : tenantRepository.findAll()) {
            if (tenant.getStatus() == TenantStatus.PROVISIONING || tenant.getStatus() == TenantStatus.PROVISIONING_FAILED) {
                continue;
            }
            try {
                if (lifecycle.recordExisting(tenant.getId())) {
                    recorded++;
                }
            } catch (RuntimeException e) {
                log.error("Could not record the subscription of tenant {}: {}", tenant.getId(), e.getMessage());
            }
        }
        if (recorded > 0) {
            log.info("Recorded subscriptions of {} existing tenant(s)", recorded);
        }
    }
}

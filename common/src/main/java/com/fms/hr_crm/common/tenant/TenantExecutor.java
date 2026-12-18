package com.fms.hr_crm.common.tenant;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Runs background work (scheduled jobs, workers, webhooks) inside one tenant. The tenant id must come from data the
 * app owns, such as a job row, never from an incoming payload alone.
 */
@Component
@Slf4j
public class TenantExecutor {

    public <T> T callAs(UUID tenantId, Supplier<T> work) {
        log.debug("Running background work as tenant {}", tenantId);
        return TenantContext.callAs(tenantId, work);
    }

    public void runAs(UUID tenantId, Runnable work) {
        log.debug("Running background work as tenant {}", tenantId);
        TenantContext.runAs(tenantId, work);
    }
}

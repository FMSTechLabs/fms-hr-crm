package com.fms.hr_crm.tenant.voice.compliance;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.tenant.TenantExecutor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Daily: applies every active agency's retention rules. One agency failing does not stop the rest. */
@Component
@RequiredArgsConstructor
@Slf4j
public class RetentionScheduler {

    private final TenantDirectoryApi tenants;
    private final TenantExecutor executor;
    private final RetentionService retention;

    @Scheduled(cron = "${voice.compliance.retention-cron:0 30 2 * * *}", zone = "UTC")
    public void daily() {
        run();
    }

    public int run() {
        int removed = 0;
        for (var tenantId : tenants.listActiveTenantIds()) {
            try {
                var result = executor.callAs(tenantId, () -> retention.purge(tenantId));
                removed += result.recordings() + result.transcripts();
            } catch (RuntimeException e) {
                log.error("Retention of tenant {} failed: {}", tenantId, e.toString());
            }
        }
        return removed;
    }
}

package com.fms.hr_crm.tenant.reminders;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.tenant.TenantExecutor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Checks every active organisation for reminders that are due. One organisation failing does not stop the rest. */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "app.reminders", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReminderScheduler {

    private final TenantDirectoryApi tenants;
    private final TenantExecutor executor;
    private final ReminderService reminders;

    @Scheduled(fixedDelayString = "${app.reminders.poll-delay:1m}", initialDelayString = "${app.reminders.initial-delay:30s}")
    public void tick() {
        run();
    }

    /** Returns how many reminders were sent. */
    public int run() {
        int sent = 0;
        for (var tenantId : tenants.listActiveTenantIds()) {
            try {
                var result = executor.callAs(tenantId, () -> reminders.sendDue(tenantId));
                sent += result.appointments() + result.tasks();
            } catch (RuntimeException e) {
                log.error("Reminders of tenant {} could not be sent: {}", tenantId, e.toString());
            }
        }
        return sent;
    }
}

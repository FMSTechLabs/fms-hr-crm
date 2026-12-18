package com.fms.hr_crm.platform.billing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs {@link BillingDailyRun} on the configured schedule ({@code app.billing.jobs.*}). */
@Component
@ConditionalOnProperty(prefix = "app.billing.jobs", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class BillingJobs {

    private final BillingDailyRun dailyRun;

    @Scheduled(cron = "${app.billing.jobs.cron:0 15 1 * * *}", zone = "UTC")
    public void daily() {
        log.info("Daily billing run starting");
        dailyRun.run();
    }
}

package com.fms.hr_crm.notification.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

/**
 * {@code app.notification.outbox.*}: how often the outbox is checked, how many emails a pass sends, and the waits
 * between attempts. An email that fails after the last wait is a dead letter that staff can send again.
 */
@ConfigurationProperties(prefix = "app.notification.outbox")
public record OutboxProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("5s") Duration pollDelay,
        @DefaultValue("20") int batchSize,
        @DefaultValue({"1m", "5m", "30m", "2h", "6h"}) List<Duration> retryDelays,
        @DefaultValue("10m") Duration stuckAfter) {

    /** Attempts in all: the first one plus one per retry delay. */
    public int maxAttempts() {
        return retryDelays.size() + 1;
    }
}

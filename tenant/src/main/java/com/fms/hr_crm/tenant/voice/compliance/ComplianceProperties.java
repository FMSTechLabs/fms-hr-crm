package com.fms.hr_crm.tenant.voice.compliance;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.LocalTime;

/**
 * Calling hours used until an agency saves its own ({@code voice.compliance}). Equal start and end means all day.
 */
@ConfigurationProperties("voice.compliance")
public record ComplianceProperties(LocalTime defaultWindowStart, LocalTime defaultWindowEnd, String retentionCron) {

    public ComplianceProperties {
        defaultWindowStart = defaultWindowStart == null ? LocalTime.of(9, 0) : defaultWindowStart;
        defaultWindowEnd = defaultWindowEnd == null ? LocalTime.of(21, 0) : defaultWindowEnd;
        retentionCron = retentionCron == null || retentionCron.isBlank() ? "0 30 2 * * *" : retentionCron;
    }
}

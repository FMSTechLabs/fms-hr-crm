package com.fms.hr_crm.tenant.voice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Tuning for placing calls and the background job worker ({@code voice.calling.*}).
 *
 * @param leadCooldownSeconds  minimum gap between two calls to the same lead
 * @param pollIntervalSeconds  how often a call's status is fetched from the provider as a webhook fallback
 * @param pollGiveUpMinutes    stop polling a call that is still not finished after this long
 * @param workerEnabled        run the scheduled job worker (tests switch it off and drive jobs by hand)
 * @param workerBatchSize      jobs claimed per worker tick
 * @param jobLockSeconds       how long a claimed job stays locked before another worker may reclaim it
 * @param maxAttempts          attempts before a failing job is moved to the dead-letter state
 */
@ConfigurationProperties(prefix = "voice.calling")
public record VoiceCallingProperties(
        @DefaultValue("60") int leadCooldownSeconds,
        @DefaultValue("60") int pollIntervalSeconds,
        @DefaultValue("180") int pollGiveUpMinutes,
        @DefaultValue("true") boolean workerEnabled,
        @DefaultValue("20") int workerBatchSize,
        @DefaultValue("120") int jobLockSeconds,
        @DefaultValue("5") int maxAttempts
) {}

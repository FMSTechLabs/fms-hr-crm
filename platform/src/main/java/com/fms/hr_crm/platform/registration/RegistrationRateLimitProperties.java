package com.fms.hr_crm.platform.registration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/** {@code app.rate-limit.registration}: sign-ups per client address (in memory; one app instance). */
@ConfigurationProperties(prefix = "app.rate-limit.registration")
public record RegistrationRateLimitProperties(
        @DefaultValue("5") int requests,
        @DefaultValue("1h") Duration period) {
}

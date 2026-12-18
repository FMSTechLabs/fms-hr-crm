package com.fms.hr_crm.auth.password;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code app.account-security.*}: password rules and the lifetime of emailed links.
 *
 * @param passwordMinLength   shortest password allowed
 * @param passwordHistory     how many earlier passwords may not be reused (the current one is always refused)
 * @param resetLinkExpiry     how long a password-reset link works
 * @param verifyLinkExpiry    how long an email-verification link works
 * @param linksPerHour        most reset or verification emails per user per hour
 */
@ConfigurationProperties(prefix = "app.account-security")
public record AccountSecurityProperties(
        @DefaultValue("8") int passwordMinLength,
        @DefaultValue("5") int passwordHistory,
        @DefaultValue("1h") Duration resetLinkExpiry,
        @DefaultValue("24h") Duration verifyLinkExpiry,
        @DefaultValue("3") int linksPerHour) {
}

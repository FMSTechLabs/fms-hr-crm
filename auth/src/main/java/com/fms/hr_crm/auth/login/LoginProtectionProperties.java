package com.fms.hr_crm.auth.login;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code app.login-protection.*}: lockout after failed sign-ins.
 *
 * @param maxFailures  failed sign-ins in a row before the account is locked for a while
 * @param lockDuration how long it stays locked
 */
@ConfigurationProperties(prefix = "app.login-protection")
public record LoginProtectionProperties(@DefaultValue("5") int maxFailures,
                                        @DefaultValue("15m") Duration lockDuration) {
}

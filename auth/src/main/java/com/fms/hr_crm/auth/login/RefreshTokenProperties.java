package com.fms.hr_crm.auth.login;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code auth.refresh-token.*}.
 *
 * @param expirationDays how long a refresh token works
 * @param reuseGrace     how long after a refresh the replaced token may still arrive without counting as stolen
 *                       (a second browser tab, or a request that crossed the refresh); it is refused either way
 */
@ConfigurationProperties(prefix = "auth.refresh-token")
public record RefreshTokenProperties(@DefaultValue("7") long expirationDays,
                                     @DefaultValue("30s") Duration reuseGrace) {
}

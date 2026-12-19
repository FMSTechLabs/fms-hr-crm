package com.fms.hr_crm.auth.invitation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code app.invitations.*}.
 *
 * @param expiry         how long an invitation link works (default 48 hours)
 * @param resendCooldown the least time between two sends of the same invitation
 * @param maxSends       how many times one invitation may be sent, the first send included
 */
@ConfigurationProperties(prefix = "app.invitations")
public record InvitationProperties(
        @DefaultValue("48h") Duration expiry,
        @DefaultValue("1m") Duration resendCooldown,
        @DefaultValue("5") int maxSends) {
}

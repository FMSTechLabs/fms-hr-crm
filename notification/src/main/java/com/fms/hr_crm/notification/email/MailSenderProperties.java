package com.fms.hr_crm.notification.email;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code app.mail.*} as far as sending goes: whether to send, and the sender identity. */
@ConfigurationProperties(prefix = "app.mail")
public record MailSenderProperties(boolean enabled, String from, String fromName) {
}

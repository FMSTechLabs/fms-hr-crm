package com.fms.hr_crm.auth.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.mail.*}: whether to send, the sender identity, and the web app's login URL.
 */
@ConfigurationProperties(prefix = "app.mail")
public record AppMailProperties(boolean enabled, String from, String fromName, String loginUrl) {
}

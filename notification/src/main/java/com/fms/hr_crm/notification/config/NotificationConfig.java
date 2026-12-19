package com.fms.hr_crm.notification.config;

import com.fms.hr_crm.notification.email.MailSenderProperties;
import com.fms.hr_crm.notification.outbox.OutboxProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties({MailSenderProperties.class, OutboxProperties.class})
public class NotificationConfig {
}

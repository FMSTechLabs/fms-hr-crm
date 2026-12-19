package com.fms.hr_crm.tenant.reminders;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ReminderProperties.class)
public class ReminderConfig {
}

package com.fms.hr_crm.auth.config;

import com.fms.hr_crm.auth.notification.AppMailProperties;
import com.fms.hr_crm.auth.invitation.InvitationProperties;
import com.fms.hr_crm.auth.password.AccountSecurityProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Turns on @Async (welcome emails run on Spring Boot's task executor) and binds app.mail.*. */
@Configuration
@EnableAsync
@EnableConfigurationProperties({AppMailProperties.class, InvitationProperties.class, AccountSecurityProperties.class})
public class AsyncMailConfig {
}

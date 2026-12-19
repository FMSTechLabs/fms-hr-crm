package com.fms.hr_crm.notification.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Used while {@code app.mail.enabled} is false (local and tests): records that an email would
 * have gone out. Only the recipient and subject are logged, never the body, which can hold a
 * temporary password.
 */
@Component
@ConditionalOnProperty(prefix = "app.mail", name = "enabled", havingValue = "false", matchIfMissing = true)
@Slf4j
public class LoggingEmailSender implements EmailSender {

    @Override
    public void send(EmailMessage message) {
        log.info("Email sending is disabled (app.mail.enabled=false). Would have sent to {}: {}",
                message.to(), message.subject());
    }
}

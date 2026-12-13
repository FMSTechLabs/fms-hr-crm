package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.event.UserCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends the welcome email once the new user is committed, off the request thread so a slow or
 * failing mail server never delays or breaks user creation.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UserCreatedEmailListener {

    private final WelcomeEmailComposer composer;
    private final EmailSender emailSender;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserCreated(UserCreatedEvent event) {
        try {
            emailSender.send(composer.compose(event));
        } catch (RuntimeException e) {
            log.error("Welcome email to {} failed: {}", event.email(), e.getMessage());
            log.debug("Welcome email failure detail", e);
        }
    }
}

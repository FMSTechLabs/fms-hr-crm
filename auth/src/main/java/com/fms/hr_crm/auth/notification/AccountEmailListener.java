package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.invitation.AccountActivatedEvent;
import com.fms.hr_crm.auth.invitation.InvitationSentEvent;
import com.fms.hr_crm.auth.password.AccountEmailEvent;
import com.fms.hr_crm.common.event.EmailRequestedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Writes the invitation, activation and account (password reset, verification, security notice) emails and hands
 * them to the notification module's outbox. It runs in the transaction of the change, so the email is kept only if
 * the change commits and is then sent with retries, off the request thread.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AccountEmailListener {

    private final InvitationEmailComposer composer;
    private final AccountEmailComposer accountComposer;
    private final ApplicationEventPublisher publisher;

    @EventListener
    public void onInvitationSent(InvitationSentEvent event) {
        queue("Invitation", composer.invitation(event));
    }

    @EventListener
    public void onAccountActivated(AccountActivatedEvent event) {
        queue("Activation", composer.activated(event));
    }

    @EventListener
    public void onAccountEmail(AccountEmailEvent event) {
        queue(event.kind().name(), accountComposer.compose(event));
    }

    private void queue(String kind, EmailRequestedEvent email) {
        log.debug("{} email to {} handed to the outbox", kind, email.to());
        publisher.publishEvent(email);
    }
}

package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.invitation.AccountActivatedEvent;
import com.fms.hr_crm.auth.invitation.InvitationSentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends invitation and activation emails once the change is committed, off the request thread, so a slow or failing
 * mail server never delays or breaks the invitation. A failed send can be repeated with "resend invitation".
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InvitationEmailListener {

    private final InvitationEmailComposer composer;
    private final EmailSender emailSender;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInvitationSent(InvitationSentEvent event) {
        send("Invitation", event.email(), () -> composer.invitation(event));
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAccountActivated(AccountActivatedEvent event) {
        send("Activation", event.email(), () -> composer.activated(event));
    }

    private void send(String kind, String to, java.util.function.Supplier<EmailMessage> message) {
        try {
            emailSender.send(message.get());
        } catch (RuntimeException e) {
            log.error("{} email to {} failed: {}", kind, to, e.getMessage());
            log.debug("{} email failure detail", kind, e);
        }
    }
}

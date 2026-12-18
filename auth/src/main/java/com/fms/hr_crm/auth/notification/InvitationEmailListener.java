package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.invitation.AccountActivatedEvent;
import com.fms.hr_crm.auth.invitation.InvitationSentEvent;
import com.fms.hr_crm.auth.password.AccountEmailEvent;
import com.fms.hr_crm.common.event.EmailRequestedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends invitation, activation and account (password, verification) emails once the change is committed, off the request thread, so a slow or failing
 * mail server never delays or breaks the invitation. A failed send can be repeated with "resend invitation".
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InvitationEmailListener {

    private final InvitationEmailComposer composer;
    private final AccountEmailComposer accountComposer;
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

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAccountEmail(AccountEmailEvent event) {
        send(event.kind().name(), event.email(), () -> accountComposer.compose(event));
    }

    /** Emails other modules ask for (invoices, receipts, billing notices). */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEmailRequested(EmailRequestedEvent event) {
        send("Requested", event.to(), () -> new EmailMessage(event.to(), event.subject(), event.textBody(),
                event.htmlBody(), event.attachments()));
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

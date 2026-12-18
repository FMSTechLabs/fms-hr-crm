package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.invitation.AccountActivatedEvent;
import com.fms.hr_crm.auth.invitation.InvitationSentEvent;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class InvitationEmailListenerTest {

    private final InvitationEmailComposer composer = mock(InvitationEmailComposer.class);
    private final EmailSender sender = mock(EmailSender.class);
    private final AccountEmailComposer accountComposer = mock(AccountEmailComposer.class);
    private final InvitationEmailListener listener = new InvitationEmailListener(composer, accountComposer, sender);

    private final InvitationSentEvent sent = new InvitationSentEvent("a@x.local", "A", "Acme", UserRole.TENANT_AGENT,
            "t", LocalDateTime.now());

    @Test
    void sendsTheInvitationAndTheActivationEmails() {
        var invitation = new EmailMessage("a@x.local", "s", "t", "h");
        var activated = new EmailMessage("a@x.local", "s2", "t", "h");
        when(composer.invitation(sent)).thenReturn(invitation);
        var event = new AccountActivatedEvent("a@x.local", "A", "Acme");
        when(composer.activated(event)).thenReturn(activated);

        listener.onInvitationSent(sent);
        listener.onAccountActivated(event);

        verify(sender).send(invitation);
        verify(sender).send(activated);
    }

    @Test
    void aMailFailureIsLoggedNotThrown() {
        when(composer.invitation(any())).thenReturn(new EmailMessage("a@x.local", "s", "t", "h"));
        doThrow(new EmailDeliveryException("smtp down", null)).when(sender).send(any());
        assertThatCode(() -> listener.onInvitationSent(sent)).doesNotThrowAnyException();
    }

    @Test
    void sendsAccountEmails() {
        var event = com.fms.hr_crm.auth.password.AccountEmailEvent.passwordChanged("a@x.local", "A");
        var message = new EmailMessage("a@x.local", "s", "t", "h");
        when(accountComposer.compose(event)).thenReturn(message);
        listener.onAccountEmail(event);
        verify(sender).send(message);
    }
}

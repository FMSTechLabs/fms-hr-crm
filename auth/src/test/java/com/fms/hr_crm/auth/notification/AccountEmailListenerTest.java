package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.invitation.AccountActivatedEvent;
import com.fms.hr_crm.auth.invitation.InvitationSentEvent;
import com.fms.hr_crm.auth.password.AccountEmailEvent;
import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountEmailListenerTest {

    private final InvitationEmailComposer composer = mock(InvitationEmailComposer.class);
    private final AccountEmailComposer accountComposer = mock(AccountEmailComposer.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final AccountEmailListener listener = new AccountEmailListener(composer, accountComposer, publisher);

    @Test
    void composedEmailsGoToTheOutbox() {
        var sent = new InvitationSentEvent("a@x.local", "A", "Acme", UserRole.SALES_AGENT, "t", LocalDateTime.now());
        var activated = new AccountActivatedEvent("a@x.local", "A", "Acme");
        var account = new AccountEmailEvent(AccountEmailEvent.Kind.values()[0], "a@x.local", "A", "t", LocalDateTime.now());
        var invitation = new EmailRequestedEvent("a@x.local", "s", "t", "h");
        var welcome = new EmailRequestedEvent("a@x.local", "s2", "t", "h");
        var reset = new EmailRequestedEvent("a@x.local", "s3", "t", "h");
        when(composer.invitation(sent)).thenReturn(invitation);
        when(composer.activated(activated)).thenReturn(welcome);
        when(accountComposer.compose(account)).thenReturn(reset);

        listener.onInvitationSent(sent);
        listener.onAccountActivated(activated);
        listener.onAccountEmail(account);

        verify(publisher).publishEvent(invitation);
        verify(publisher).publishEvent(welcome);
        verify(publisher).publishEvent(reset);
    }
}

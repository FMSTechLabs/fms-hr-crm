package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.event.UserCreatedEvent;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserCreatedEmailListenerTest {

    private final WelcomeEmailComposer composer = mock(WelcomeEmailComposer.class);
    private final EmailSender sender = mock(EmailSender.class);
    private final UserCreatedEmailListener listener = new UserCreatedEmailListener(composer, sender);
    private final UserCreatedEvent event = new UserCreatedEvent("a@x.test", "A", "B", UserRole.TENANT_AGENT,
            UserType.TENANT, "Acme", "Temp1234!", true, "admin@x.test");

    @Test
    void sendsTheComposedWelcomeEmail() {
        var message = new EmailMessage("a@x.test", "s", "t", "h");
        when(composer.compose(event)).thenReturn(message);

        listener.onUserCreated(event);

        verify(sender).send(message);
    }

    @Test
    void swallowsDeliveryFailuresSoUserCreationIsUnaffected() {
        when(composer.compose(event)).thenReturn(new EmailMessage("a@x.test", "s", "t", "h"));
        doThrow(new EmailDeliveryException("down", null)).when(sender).send(any());

        assertThatCode(() -> listener.onUserCreated(event)).doesNotThrowAnyException();
    }
}

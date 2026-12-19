package com.fms.hr_crm.notification.outbox;

import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.notification.email.EmailDeliveryException;
import com.fms.hr_crm.notification.email.EmailMessage;
import com.fms.hr_crm.notification.email.EmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxDispatcherTest {

    private final OutboxService outbox = mock(OutboxService.class);
    private final EmailSender sender = mock(EmailSender.class);
    private final OutboxDispatcher dispatcher = new OutboxDispatcher(outbox, sender);

    @Test
    void sendsDueEmailsAndRecordsFailuresWithoutStopping() {
        var ok = UUID.randomUUID();
        var broken = UUID.randomUUID();
        var taken = UUID.randomUUID();
        var raced = UUID.randomUUID();
        var good = new EmailMessage("a@x", "s", "t", "h");
        var bad = new EmailMessage("b@x", "s", "t", "h");
        when(outbox.due()).thenReturn(List.of(broken, ok, taken, raced));
        when(outbox.claim(ok)).thenReturn(Optional.of(good));
        when(outbox.claim(broken)).thenReturn(Optional.of(bad));
        when(outbox.claim(taken)).thenReturn(Optional.empty());
        when(outbox.claim(raced)).thenThrow(new OptimisticLockingFailureException("v"));
        doThrow(new EmailDeliveryException("smtp down", new RuntimeException())).when(sender).send(bad);

        assertThat(dispatcher.dispatch()).isEqualTo(1);
        verify(outbox).recoverStuck();
        verify(outbox).sent(ok);
        verify(outbox).failed(broken, "smtp down");
        verify(outbox, never()).sent(broken);
        dispatcher.tick();
    }

    @Test
    void listenerQueuesRequestedEmails() {
        var event = new EmailRequestedEvent("a@x", "s", "t", "h");
        new OutboxEmailListener(outbox).onEmailRequested(event);
        verify(outbox).enqueue(event);
        verify(sender, never()).send(any());
    }
}

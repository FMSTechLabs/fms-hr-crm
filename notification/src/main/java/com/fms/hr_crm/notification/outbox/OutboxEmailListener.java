package com.fms.hr_crm.notification.outbox;

import com.fms.hr_crm.common.event.EmailRequestedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Every module asks for an email by publishing {@link EmailRequestedEvent}. Handled synchronously, so the email is
 * stored in the publisher's transaction: it goes out only if that change commits.
 */
@Component
@RequiredArgsConstructor
public class OutboxEmailListener {

    private final OutboxService outbox;

    @EventListener
    public void onEmailRequested(EmailRequestedEvent event) {
        outbox.enqueue(event);
    }
}

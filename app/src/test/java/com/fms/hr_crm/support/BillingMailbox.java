package com.fms.hr_crm.support;

import com.fms.hr_crm.common.event.EmailRequestedEvent;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.event.EventListener;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Captures the emails modules ask for (billing notices, invoices), for assertions. */
@TestComponent
public class BillingMailbox {

    private final List<EmailRequestedEvent> sent = new CopyOnWriteArrayList<>();

    @EventListener
    void onEmail(EmailRequestedEvent event) {
        sent.add(event);
    }

    public List<EmailRequestedEvent> to(String email) {
        return sent.stream().filter(e -> e.to().equalsIgnoreCase(email)).toList();
    }
}

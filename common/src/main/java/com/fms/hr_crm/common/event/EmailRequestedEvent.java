package com.fms.hr_crm.common.event;

import java.util.List;

/**
 * A module asks for an email to be sent. The notification module stores it in the publisher's transaction (the
 * outbox) and sends it after that commits, with retries. Never put a password or a secret in it.
 */
public record EmailRequestedEvent(String to, String subject, String textBody, String htmlBody,
                                  List<EmailAttachment> attachments) {

    public EmailRequestedEvent {
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }

    public EmailRequestedEvent(String to, String subject, String textBody, String htmlBody) {
        this(to, subject, textBody, htmlBody, List.of());
    }
}

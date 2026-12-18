package com.fms.hr_crm.common.event;

import java.util.List;

/**
 * A module asks for an email to be sent (the auth module owns delivery). Sent after the publishing transaction
 * commits, or at once when there is none. Never put a password or a secret in it.
 */
public record EmailRequestedEvent(String to, String subject, String textBody, String htmlBody,
                                  List<EmailAttachment> attachments) {

    public EmailRequestedEvent {
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }
}

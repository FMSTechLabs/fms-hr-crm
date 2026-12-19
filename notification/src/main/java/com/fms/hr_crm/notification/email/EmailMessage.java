package com.fms.hr_crm.notification.email;

import com.fms.hr_crm.common.event.EmailAttachment;

import java.util.List;

/** A ready-to-send email with a plain-text body, an HTML alternative and optional attachments. */
public record EmailMessage(String to, String subject, String textBody, String htmlBody,
                           List<EmailAttachment> attachments) {

    public EmailMessage {
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }

    public EmailMessage(String to, String subject, String textBody, String htmlBody) {
        this(to, subject, textBody, htmlBody, List.of());
    }
}

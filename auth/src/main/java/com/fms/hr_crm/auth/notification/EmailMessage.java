package com.fms.hr_crm.auth.notification;

/** A ready-to-send email with a plain-text body and an HTML alternative. */
public record EmailMessage(String to, String subject, String textBody, String htmlBody) {
}

package com.fms.hr_crm.auth.notification;

/** Delivers an email. One implementation sends over SMTP, the other only logs. */
public interface EmailSender {

    void send(EmailMessage message);
}

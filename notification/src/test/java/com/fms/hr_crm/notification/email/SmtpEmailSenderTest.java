package com.fms.hr_crm.notification.email;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SmtpEmailSenderTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final SmtpEmailSender sender = new SmtpEmailSender(mailSender,
            new MailSenderProperties(true, "no-reply@hrcrm.test", "HR CRM"));

    @Test
    void sendsMimeMessageWithSenderRecipientAndSubject() throws Exception {
        var mime = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mime);

        sender.send(new EmailMessage("asha@acme.test", "Welcome", "text", "<p>html</p>"));

        verify(mailSender).send(mime);
        assertThat(mime.getFrom()[0].toString()).contains("no-reply@hrcrm.test").contains("HR CRM");
        assertThat(mime.getAllRecipients()[0].toString()).isEqualTo("asha@acme.test");
        assertThat(mime.getSubject()).isEqualTo("Welcome");
    }

    @Test
    void wrapsMailServerFailures() {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailSendException("refused")).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> sender.send(new EmailMessage("a@x.test", "s", "t", "h")))
                .isInstanceOf(EmailDeliveryException.class);
    }

    @Test
    void redirectAndReplyToAreApplied() throws Exception {
        var redirecting = new SmtpEmailSender(mailSender,
                new MailSenderProperties(true, "me@gmail.test", "HR CRM", "help@hrcrm.test", "me@gmail.test"));
        var mime = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mime);

        redirecting.send(new EmailMessage("client@acme.test", "Your invitation", "text", "<p>html</p>"));

        assertThat(mime.getAllRecipients()).hasSize(1);
        assertThat(mime.getAllRecipients()[0].toString()).isEqualTo("me@gmail.test");
        assertThat(mime.getSubject()).isEqualTo("[for client@acme.test] Your invitation");
        assertThat(mime.getReplyTo()[0].toString()).isEqualTo("help@hrcrm.test");
    }
}

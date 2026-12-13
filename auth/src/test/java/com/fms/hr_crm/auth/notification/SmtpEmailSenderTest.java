package com.fms.hr_crm.auth.notification;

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
            new AppMailProperties(true, "no-reply@hrcrm.test", "HR CRM", "https://app.hrcrm.test"));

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
}

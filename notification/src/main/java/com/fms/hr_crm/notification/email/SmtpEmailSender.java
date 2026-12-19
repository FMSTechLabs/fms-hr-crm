package com.fms.hr_crm.notification.email;

import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/** Sends email through the SMTP server configured under {@code spring.mail.*}, honouring reply-to and redirect-to. */
@Component
@ConditionalOnProperty(prefix = "app.mail", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final MailSenderProperties properties;

    @Override
    public void send(EmailMessage message) {
        try {
            var mime = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.from(), properties.fromName());
            if (properties.hasReplyTo()) {
                helper.setReplyTo(properties.replyTo());
            }
            if (properties.redirecting()) {
                helper.setTo(properties.redirectTo());
                helper.setSubject("[for " + message.to() + "] " + message.subject());
            } else {
                helper.setTo(message.to());
                helper.setSubject(message.subject());
            }
            helper.setText(message.textBody(), message.htmlBody());
            for (var attachment : message.attachments()) {
                helper.addAttachment(attachment.fileName(), new ByteArrayResource(attachment.content()),
                        attachment.contentType());
            }
            mailSender.send(mime);
            if (properties.redirecting()) {
                log.info("Email for {} sent to the redirect address instead: {}", message.to(), message.subject());
            } else {
                log.info("Email sent to {}: {}", message.to(), message.subject());
            }
        } catch (MessagingException | UnsupportedEncodingException | MailException e) {
            throw new EmailDeliveryException("Could not send email to " + message.to(), e);
        }
    }
}

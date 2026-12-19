package com.fms.hr_crm.notification.email;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * {@code app.mail.*} as far as sending goes: whether to send, the sender identity, an optional reply-to address,
 * and an optional redirect address that receives every email instead of its real recipient (local and test
 * environments only, so test emails never reach real people; leave it empty in production).
 */
@ConfigurationProperties(prefix = "app.mail")
public record MailSenderProperties(boolean enabled, String from, String fromName, String replyTo, String redirectTo) {

    @ConstructorBinding
    public MailSenderProperties {
    }

    public MailSenderProperties(boolean enabled, String from, String fromName) {
        this(enabled, from, fromName, null, null);
    }

    boolean redirecting() {
        return redirectTo != null && !redirectTo.isBlank();
    }

    boolean hasReplyTo() {
        return replyTo != null && !replyTo.isBlank();
    }
}

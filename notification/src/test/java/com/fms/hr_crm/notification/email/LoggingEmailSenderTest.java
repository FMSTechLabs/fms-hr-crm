package com.fms.hr_crm.notification.email;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

class LoggingEmailSenderTest {

    @Test
    void acceptsMessagesWithoutSending() {
        assertThatCode(() -> new LoggingEmailSender().send(new EmailMessage("a@x.test", "s", "t", "h")))
                .doesNotThrowAnyException();
    }
}

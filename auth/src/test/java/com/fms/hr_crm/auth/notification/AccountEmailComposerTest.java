package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.password.AccountEmailEvent;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class AccountEmailComposerTest {

    private final AccountEmailComposer composer =
            new AccountEmailComposer(new AppMailProperties(true, "no-reply@x.local", "HR CRM", "https://app.x.local"));

    @Test
    void resetEmailLinksToTheResetPage() {
        var email = composer.compose(new AccountEmailEvent(AccountEmailEvent.Kind.PASSWORD_RESET, "a@x.local", "Asha",
                "tok", LocalDateTime.of(2026, 12, 20, 9, 0)));
        assertThat(email.subject()).isEqualTo("Reset your HR CRM password");
        assertThat(email.textBody()).contains("https://app.x.local/reset-password#token=tok").contains("Hi Asha");
    }

    @Test
    void verificationEmailLinksToTheVerifyPage() {
        var email = composer.compose(new AccountEmailEvent(AccountEmailEvent.Kind.EMAIL_VERIFICATION, "a@x.local", null,
                "v", LocalDateTime.now()));
        assertThat(email.textBody()).contains("/verify-email#token=v").startsWith("Hi there");
    }

    @Test
    void passwordChangedEmailHasNoLink() {
        var email = composer.compose(AccountEmailEvent.passwordChanged("a@x.local", "Asha"));
        assertThat(email.subject()).isEqualTo("Your HR CRM password was changed");
        assertThat(email.textBody()).doesNotContain("#token=");
        assertThat(AccountEmailEvent.passwordChanged("a@x.local", "A").toString()).contains("token=***");
    }
}

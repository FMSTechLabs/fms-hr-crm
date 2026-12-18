package com.fms.hr_crm.auth.password;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy(
            new AccountSecurityProperties(8, 5, Duration.ofHours(1), Duration.ofHours(24), 3));

    @Test
    void acceptsAReasonablePassword() {
        assertThatCode(() -> policy.validate("Mango42tree", "a@x.local")).doesNotThrowAnyException();
    }

    @Test
    void refusesWeakPasswords() {
        assertThatThrownBy(() -> policy.validate("Ab1", "a@x.local")).hasMessageContaining("at least 8");
        assertThatThrownBy(() -> policy.validate("abcdefghij", "a@x.local")).hasMessageContaining("letter and one digit");
        assertThatThrownBy(() -> policy.validate("1234567890", "a@x.local")).hasMessageContaining("letter and one digit");
        assertThatThrownBy(() -> policy.validate("Password123", "a@x.local")).hasMessageContaining("too common");
        assertThatThrownBy(() -> policy.validate("me1@x.local", "ME1@x.local")).hasMessageContaining("email");
        assertThatThrownBy(() -> policy.validate("a1".repeat(65), "a@x.local")).hasMessageContaining("at most 128");
        assertThatThrownBy(() -> policy.validate(null, "a@x.local")).isInstanceOf(IllegalArgumentException.class);
    }
}

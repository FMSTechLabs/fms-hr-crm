package com.fms.hr_crm.auth.password;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * Password strength rules (§4.4): long enough, at most 128 characters, a letter and a digit, not the email address,
 * and not one of the most common passwords. Throws {@link IllegalArgumentException} with a message for the user.
 */
@Component
@RequiredArgsConstructor
public class PasswordPolicy {

    static final int MAX_LENGTH = 128;
    private static final Set<String> COMMON = Set.of(
            "password", "password1", "password12", "password123", "passw0rd", "12345678", "123456789", "1234567890",
            "qwerty123", "qwertyui", "iloveyou1", "admin123", "welcome1", "welcome123", "letmein1", "abc12345",
            "11111111", "00000000", "changeme1", "test1234");

    private final AccountSecurityProperties properties;

    public void validate(String password, String email) {
        if (password == null || password.length() < properties.passwordMinLength()) {
            throw new IllegalArgumentException(
                    "Password must be at least " + properties.passwordMinLength() + " characters");
        }
        if (password.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Password must be at most " + MAX_LENGTH + " characters");
        }
        if (password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            throw new IllegalArgumentException("Password must contain at least one letter and one digit");
        }
        var lower = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower)) {
            throw new IllegalArgumentException("This password is too common. Please choose another one.");
        }
        if (email != null && lower.equals(email.trim().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Password must not be your email address");
        }
    }
}

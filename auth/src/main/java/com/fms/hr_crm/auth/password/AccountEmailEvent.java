package com.fms.hr_crm.auth.password;

import java.time.LocalDateTime;

/**
 * An account email to send after commit. {@code token} and {@code expiresAt} are set for links only; the token is
 * masked in {@link #toString()}.
 */
public record AccountEmailEvent(Kind kind, String email, String firstName, String token, LocalDateTime expiresAt) {

    public enum Kind { PASSWORD_RESET, PASSWORD_CHANGED, EMAIL_VERIFICATION }

    public static AccountEmailEvent passwordChanged(String email, String firstName) {
        return new AccountEmailEvent(Kind.PASSWORD_CHANGED, email, firstName, null, null);
    }

    @Override
    public String toString() {
        return "AccountEmailEvent[kind=" + kind + ", email=" + email + ", token=***]";
    }
}

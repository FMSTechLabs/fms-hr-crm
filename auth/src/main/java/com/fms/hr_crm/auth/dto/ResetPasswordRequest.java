package com.fms.hr_crm.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** A new password chosen from a password-reset link. */
public record ResetPasswordRequest(@NotBlank String token, @NotBlank String newPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[token=***, newPassword=***]";
    }
}

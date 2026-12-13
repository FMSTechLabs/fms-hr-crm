package com.fms.hr_crm.common.api.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request to reset any user's password without requiring the current password.
 * Passed to {@link UserAccountApi#adminResetPassword}.
 */
public record ResetPasswordRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8) String newPassword
) {}
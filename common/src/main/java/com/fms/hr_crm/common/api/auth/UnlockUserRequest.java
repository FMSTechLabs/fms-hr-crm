package com.fms.hr_crm.common.api.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Request to unlock a suspended or inactive user account.
 * Passed to {@link UserAccountApi#unlockUser}.
 */
public record UnlockUserRequest(
        @NotBlank @Email String email
) {}
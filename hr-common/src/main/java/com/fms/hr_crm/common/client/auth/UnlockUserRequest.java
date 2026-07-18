package com.fms.hr_crm.common.client.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Request to unlock a suspended or inactive user account.
 * Sent via Feign to POST /auth/admin/unlock-user in auth-service.
 */
public record UnlockUserRequest(
        @NotBlank @Email String email
) {}
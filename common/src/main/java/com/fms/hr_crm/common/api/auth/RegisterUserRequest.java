package com.fms.hr_crm.common.api.auth;

import java.util.UUID;

/**
 * Mirrors the auth module's RegisterRequest record.
 * Passed to {@link UserAccountApi#registerUser} when provisioning a new user.
 */
public record RegisterUserRequest(
        String email,
        String password,
        String firstName,
        String lastName,
        String role,
        String userType,
        UUID tenantId,
        String tenantName   // shown in the welcome email; may be null
) {}
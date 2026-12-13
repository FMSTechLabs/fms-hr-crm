package com.fms.hr_crm.common.client.auth;

import java.util.UUID;

/**
 * Matches auth-service's RegisterRequest record.
 * Sent via Feign to POST /auth/register when provisioning a new user.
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
package com.fms.hr_crm.common.api.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

/**
 * Passed to {@link UserAccountApi#inviteUser}: creates a login that cannot sign in yet and emails an invitation link.
 *
 * @param role     auth role name, e.g. TENANT_AGENT
 * @param userType TENANT or PLATFORM
 * @param tenantId NULL for platform staff
 */
public record InviteUserRequest(
        @NotBlank @Email String email,
        String firstName,
        String lastName,
        @NotBlank String role,
        @NotBlank String userType,
        UUID tenantId
) {}

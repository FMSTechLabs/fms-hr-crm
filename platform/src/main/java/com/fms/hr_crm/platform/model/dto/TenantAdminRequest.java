package com.fms.hr_crm.platform.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request body for POST /platform/tenants/{id}/admin — invites a new TENANT_ADMIN by email. */
public record TenantAdminRequest(
        @NotBlank @Email String email,
        @NotBlank String firstName,
        @NotBlank String lastName
) {}
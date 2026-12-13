package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.model.entity.TenantPlan;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTenantRequest(
        @NotBlank String name,
        @NotNull TenantPlan plan,
        @NotBlank @Email String adminEmail,
        @NotBlank String adminFirstName,
        @NotBlank String adminLastName,
        @NotBlank @Size(min = 8) String adminPassword
) {}

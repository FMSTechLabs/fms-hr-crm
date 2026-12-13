package com.fms.hr_crm.auth.dto;

import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.common.model.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record RegisterRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, message = "Password must be at least 8 characters") String password,
        String firstName,
        String lastName,
        @NotNull UserRole role,
        @NotNull UserType userType,
        UUID tenantId,      // NULL for PLATFORM users
        String tenantName   // denormalized, required when userType=TENANT
) {}

package com.fms.hr_crm.tenant.model.dto.request;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record CreateClientRequest(
        @NotBlank String firstName,
        String lastName,
        String email,
        String phone,
        UUID leadId
) {}

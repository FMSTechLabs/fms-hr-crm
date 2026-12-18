package com.fms.hr_crm.platform.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateTenantRequest(
        @NotBlank String name,
        @NotBlank String plan
) {}
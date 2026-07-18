package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.model.entity.TenantPlan;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateTenantRequest(
        @NotBlank String name,
        @NotNull TenantPlan plan
) {}
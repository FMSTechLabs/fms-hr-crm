package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.model.entity.TenantPlan;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record UpdateSubscriptionRequest(
        @NotNull TenantPlan plan,
        LocalDateTime expiresAt
) {}
package com.fms.hr_crm.tenant.voice.model.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CostEstimateRequest(
        @NotNull UUID costConfigurationId,
        @NotNull @Min(0) @Max(86400) Integer durationSeconds
) {}

package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.plan.PlanFeature;
import com.fms.hr_crm.platform.plan.SupportLevel;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** Creates or edits a plan. Null prices mean "contact us"; null limits mean unlimited. */
public record PlanRequest(
        @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{1,29}", message = "use capital letters, digits and _") String code,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @DecimalMin("0") BigDecimal monthlyPrice,
        @DecimalMin("0") BigDecimal annualPrice,
        @NotBlank @Size(min = 3, max = 3) String currency,
        @Min(0) @Max(365) int trialDays,
        @Min(0) Integer maxUsers,
        @Min(0) Integer maxRecruiters,
        @Min(0) Integer maxViewers,
        @Min(0) Integer maxTeams,
        @Min(0) Long storageLimitMb,
        @Min(0) Integer aiMinutesPerMonth,
        @Min(0) Integer aiCallsPerMonth,
        @NotNull SupportLevel supportLevel,
        boolean selfService,
        boolean highlighted,
        boolean active,
        int sortOrder,
        Set<PlanFeature> featureFlags,
        @Size(max = 12) List<@NotBlank @Size(max = 200) String> features
) {}

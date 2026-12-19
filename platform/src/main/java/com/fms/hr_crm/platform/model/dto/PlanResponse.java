package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.plan.Plan;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A plan, for the pricing page and platform staff.
 *
 * @param monthlyPrice null means "contact us"
 * @param maxRecruiters null means unlimited (likewise the other limits)
 */
public record PlanResponse(
        UUID id,
        String code,
        String name,
        String description,
        BigDecimal monthlyPrice,
        BigDecimal annualPrice,
        String currency,
        int trialDays,
        Integer maxUsers,
        Integer maxRecruiters,
        Integer maxViewers,
        Integer maxTeams,
        Long storageLimitMb,
        Integer aiMinutesPerMonth,
        Integer aiCallsPerMonth,
        String supportLevel,
        boolean selfService,
        boolean highlighted,
        boolean active,
        int sortOrder,
        List<String> featureFlags,
        List<String> features
) {
    public static PlanResponse from(Plan p) {
        return new PlanResponse(p.getId(), p.getCode(), p.getName(), p.getDescription(), p.getMonthlyPrice(),
                p.getAnnualPrice(), p.getCurrency(), p.getTrialDays(), p.getMaxUsers(), p.getMaxRecruiters(),
                p.getMaxViewers(), p.getMaxTeams(), p.getStorageLimitMb(), p.getAiMinutesPerMonth(),
                p.getAiCallsPerMonth(), p.getSupportLevel().name(), p.isSelfService(), p.isHighlighted(), p.isActive(),
                p.getSortOrder(), p.getFeatures().stream().map(Enum::name).sorted().toList(), List.copyOf(p.getHighlights()));
    }
}

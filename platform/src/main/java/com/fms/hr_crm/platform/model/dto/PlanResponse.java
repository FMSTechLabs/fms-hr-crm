package com.fms.hr_crm.platform.model.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * A plan on the public pricing page.
 *
 * @param monthlyPrice null means "contact us"
 * @param maxRecruiters null means unlimited (likewise the other limits)
 */
public record PlanResponse(
        String code,
        String name,
        String description,
        BigDecimal monthlyPrice,
        String currency,
        Integer maxRecruiters,
        Integer maxViewers,
        Long storageLimitMb,
        boolean selfService,
        boolean highlighted,
        List<String> features
) {}

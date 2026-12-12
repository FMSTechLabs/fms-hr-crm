package com.fms.hr_crm.tenant.voice.service.cost;

import java.math.BigDecimal;

/** Estimated cost of one call. All money values are in {@code currency}, rounded to 4 decimals. */
public record CostBreakdown(
        int durationSeconds,
        int aiBillableSeconds,
        int telephonyBillableSeconds,
        BigDecimal aiCost,
        BigDecimal telephonyCost,
        BigDecimal additionalCharges,
        BigDecimal subtotal,
        BigDecimal tax,
        BigDecimal total,
        String currency
) {}

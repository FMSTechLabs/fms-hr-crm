package com.fms.hr_crm.tenant.voice.provider.model;

import java.math.BigDecimal;

/**
 * Usage as reported by the provider. {@code providerCost} is null when the provider does not report cost;
 * the CRM then relies on its own estimate.
 */
public record CallUsage(
        Integer durationSeconds,
        Integer billableSeconds,
        BigDecimal providerCost,
        String currency
) {
    public static CallUsage none() {
        return new CallUsage(0, 0, null, null);
    }
}

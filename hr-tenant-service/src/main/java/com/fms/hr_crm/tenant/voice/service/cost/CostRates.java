package com.fms.hr_crm.tenant.voice.service.cost;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCostConfiguration;
import com.fms.hr_crm.tenant.voice.model.enums.BillingRoundingMode;

import java.math.BigDecimal;

/** Pricing inputs for {@link VoiceCostCalculator}, independent of how they are stored. */
public record CostRates(
        String currency,
        BigDecimal aiRatePerMinute,
        int aiBillingIntervalSec,
        BigDecimal telephonyRatePerInterval,
        int telephonyBillingIntervalSec,
        BillingRoundingMode roundingMode,
        int minimumBillableSec,
        BigDecimal additionalChargePerCall,
        BigDecimal taxPercent
) {
    public static CostRates from(VoiceCostConfiguration c) {
        return new CostRates(c.getCurrency(), c.getAiRatePerMinute(), c.getAiBillingIntervalSec(),
                c.getTelephonyRatePerInterval(), c.getTelephonyBillingIntervalSec(), c.getRoundingMode(),
                c.getMinimumBillableSec(), c.getAdditionalChargePerCall(), c.getTaxPercent());
    }
}

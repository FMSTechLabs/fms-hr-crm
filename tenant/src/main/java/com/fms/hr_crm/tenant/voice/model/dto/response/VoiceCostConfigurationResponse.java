package com.fms.hr_crm.tenant.voice.model.dto.response;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCostConfiguration;
import com.fms.hr_crm.tenant.voice.model.enums.BillingRoundingMode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record VoiceCostConfigurationResponse(
        UUID id,
        UUID providerConfigId,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        String currency,
        BigDecimal aiRatePerMinute,
        int aiBillingIntervalSec,
        BigDecimal telephonyRatePerInterval,
        int telephonyBillingIntervalSec,
        BillingRoundingMode roundingMode,
        int minimumBillableSec,
        BigDecimal numberRentalMonthly,
        BigDecimal additionalChargePerCall,
        BigDecimal taxPercent,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static VoiceCostConfigurationResponse from(VoiceCostConfiguration c) {
        return new VoiceCostConfigurationResponse(c.getId(), c.getProviderConfigId(), c.getEffectiveFrom(),
                c.getEffectiveTo(), c.getCurrency(), c.getAiRatePerMinute(), c.getAiBillingIntervalSec(),
                c.getTelephonyRatePerInterval(), c.getTelephonyBillingIntervalSec(), c.getRoundingMode(),
                c.getMinimumBillableSec(), c.getNumberRentalMonthly(), c.getAdditionalChargePerCall(),
                c.getTaxPercent(), c.getCreatedAt(), c.getUpdatedAt());
    }
}

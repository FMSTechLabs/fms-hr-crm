package com.fms.hr_crm.tenant.voice.model.dto.request;

import com.fms.hr_crm.tenant.voice.model.enums.BillingRoundingMode;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Used for create and full update of a pricing row. */
public record VoiceCostConfigurationRequest(
        @NotNull UUID providerConfigId,
        @NotNull LocalDate effectiveFrom,
        LocalDate effectiveTo,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be a 3-letter ISO currency code") String currency,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal aiRatePerMinute,
        @NotNull @Min(1) @Max(3600) Integer aiBillingIntervalSec,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal telephonyRatePerInterval,
        @NotNull @Min(1) @Max(3600) Integer telephonyBillingIntervalSec,
        @NotNull BillingRoundingMode roundingMode,
        @Min(0) @Max(3600) Integer minimumBillableSec,
        @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal numberRentalMonthly,
        @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal additionalChargePerCall,
        @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal taxPercent
) {}

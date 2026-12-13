package com.fms.hr_crm.tenant.voice.service.cost;

import com.fms.hr_crm.tenant.voice.model.enums.BillingRoundingMode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Estimates the cost of a call from configurable rates. Billing intervals and rounding are applied per
 * component, so a 30-second call on a 60-second interval costs a full interval, not half.
 * Unanswered calls (0 seconds) cost nothing; per-call charges apply only to connected calls.
 */
@Component
@Slf4j
public class VoiceCostCalculator {

    private static final int MONEY_SCALE = 4;
    private static final BigDecimal SIXTY = BigDecimal.valueOf(60);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public CostBreakdown estimate(CostRates rates, int durationSeconds) {
        if (durationSeconds < 0) {
            throw new IllegalArgumentException("durationSeconds must not be negative");
        }
        int aiBillable = billableSeconds(durationSeconds, rates.aiBillingIntervalSec(), rates.roundingMode(), rates.minimumBillableSec());
        int telBillable = billableSeconds(durationSeconds, rates.telephonyBillingIntervalSec(), rates.roundingMode(), rates.minimumBillableSec());

        var aiCost = nz(rates.aiRatePerMinute())
                .multiply(BigDecimal.valueOf(aiBillable))
                .divide(SIXTY, MONEY_SCALE, RoundingMode.HALF_UP);
        var telephonyCost = nz(rates.telephonyRatePerInterval())
                .multiply(BigDecimal.valueOf(telBillable))
                .divide(BigDecimal.valueOf(rates.telephonyBillingIntervalSec()), MONEY_SCALE, RoundingMode.HALF_UP);
        var additional = durationSeconds > 0 ? nz(rates.additionalChargePerCall()) : BigDecimal.ZERO;

        var subtotal = aiCost.add(telephonyCost).add(additional).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        var tax = subtotal.multiply(nz(rates.taxPercent())).divide(HUNDRED, MONEY_SCALE, RoundingMode.HALF_UP);
        var total = subtotal.add(tax);
        log.debug("Cost estimate: {}s → ai {}s, telephony {}s, total {} {}", durationSeconds, aiBillable, telBillable, total, rates.currency());
        return new CostBreakdown(durationSeconds, aiBillable, telBillable, aiCost, telephonyCost,
                additional.setScale(MONEY_SCALE, RoundingMode.HALF_UP), subtotal, tax, total, rates.currency());
    }

    /** Seconds charged for a call of {@code durationSeconds} under the given interval and rounding rules. */
    public int billableSeconds(int durationSeconds, int intervalSeconds, BillingRoundingMode mode, int minimumSeconds) {
        if (intervalSeconds <= 0) {
            throw new IllegalArgumentException("Billing interval must be positive");
        }
        if (durationSeconds <= 0) {
            return 0;
        }
        int seconds = Math.max(durationSeconds, minimumSeconds);
        return switch (mode) {
            case EXACT -> seconds;
            case UP -> ceilDiv(seconds, intervalSeconds) * intervalSeconds;
            case NEAREST -> Math.max(1, Math.round((float) seconds / intervalSeconds)) * intervalSeconds;
        };
    }

    private static int ceilDiv(int a, int b) {
        return (a + b - 1) / b;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}

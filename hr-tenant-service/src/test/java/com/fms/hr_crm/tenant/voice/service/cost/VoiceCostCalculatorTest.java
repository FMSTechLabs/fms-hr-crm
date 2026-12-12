package com.fms.hr_crm.tenant.voice.service.cost;

import com.fms.hr_crm.tenant.voice.model.enums.BillingRoundingMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoiceCostCalculatorTest {

    private final VoiceCostCalculator calculator = new VoiceCostCalculator();

    private static CostRates rates(int aiInterval, int telInterval, BillingRoundingMode mode, int minimum, String tax, String extra) {
        return new CostRates("INR", new BigDecimal("6.00"), aiInterval, new BigDecimal("0.60"), telInterval,
                mode, minimum, new BigDecimal(extra), new BigDecimal(tax));
    }

    @Test
    void thirtySecondCallOnPerMinuteBillingCostsAFullMinute() {
        var breakdown = calculator.estimate(rates(60, 60, BillingRoundingMode.UP, 0, "0", "0"), 30);
        assertThat(breakdown.aiBillableSeconds()).isEqualTo(60);
        assertThat(breakdown.aiCost()).isEqualByComparingTo("6.00");
        assertThat(breakdown.telephonyCost()).isEqualByComparingTo("0.60");
        assertThat(breakdown.total()).isEqualByComparingTo("6.60");
    }

    @Test
    void differentIntervalsPerComponent() {
        // AI billed per second-ish (15s pulses), telephony per minute.
        var breakdown = calculator.estimate(rates(15, 60, BillingRoundingMode.UP, 0, "0", "0"), 70);
        assertThat(breakdown.aiBillableSeconds()).isEqualTo(75);
        assertThat(breakdown.aiCost()).isEqualByComparingTo("7.50");
        assertThat(breakdown.telephonyBillableSeconds()).isEqualTo(120);
        assertThat(breakdown.telephonyCost()).isEqualByComparingTo("1.20");
    }

    @Test
    void unansweredCallCostsNothingEvenWithPerCallCharge() {
        var breakdown = calculator.estimate(rates(60, 60, BillingRoundingMode.UP, 30, "18", "1.00"), 0);
        assertThat(breakdown.total()).isEqualByComparingTo("0");
    }

    @Test
    void appliesMinimumPerCallChargeAndTax() {
        var breakdown = calculator.estimate(rates(1, 1, BillingRoundingMode.EXACT, 30, "18", "1.00"), 10);
        assertThat(breakdown.aiBillableSeconds()).isEqualTo(30);
        assertThat(breakdown.aiCost()).isEqualByComparingTo("3.00");
        assertThat(breakdown.telephonyCost()).isEqualByComparingTo("18.00");
        assertThat(breakdown.subtotal()).isEqualByComparingTo("22.00");
        assertThat(breakdown.tax()).isEqualByComparingTo("3.96");
        assertThat(breakdown.total()).isEqualByComparingTo("25.96");
    }

    @ParameterizedTest
    @CsvSource({
            "UP, 61, 60, 120",
            "UP, 60, 60, 60",
            "NEAREST, 89, 60, 60",
            "NEAREST, 90, 60, 120",
            "NEAREST, 10, 60, 60",
            "EXACT, 61, 60, 61"
    })
    void roundingModes(BillingRoundingMode mode, int duration, int interval, int expected) {
        assertThat(calculator.billableSeconds(duration, interval, mode, 0)).isEqualTo(expected);
    }

    @Test
    void rejectsInvalidInput() {
        assertThatThrownBy(() -> calculator.billableSeconds(10, 0, BillingRoundingMode.UP, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.estimate(rates(60, 60, BillingRoundingMode.UP, 0, "0", "0"), -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

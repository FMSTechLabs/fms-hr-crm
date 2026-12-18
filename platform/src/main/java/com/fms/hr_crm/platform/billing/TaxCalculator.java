package com.fms.hr_crm.platform.billing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Tax on an invoice by the customer's country; a country with no rule pays no tax. */
@Service
@RequiredArgsConstructor
@Slf4j
public class TaxCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final TaxRuleRepository repository;

    public record TaxLine(String name, BigDecimal rate, BigDecimal amount) {
        static TaxLine none() {
            return new TaxLine(null, BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2));
        }
    }

    /** Tax on {@code taxable} (price after discount) for a customer in {@code country}. */
    public TaxLine calculate(String country, BigDecimal taxable) {
        if (country == null || country.isBlank()) {
            return TaxLine.none();
        }
        return repository.findByCountryIgnoreCase(country.trim())
                .map(rule -> new TaxLine(rule.getTaxName(), rule.getRate(),
                        taxable.multiply(rule.getRate()).divide(HUNDRED, 2, RoundingMode.HALF_UP)))
                .orElseGet(() -> {
                    log.debug("No tax rule for {}", country);
                    return TaxLine.none();
                });
    }
}

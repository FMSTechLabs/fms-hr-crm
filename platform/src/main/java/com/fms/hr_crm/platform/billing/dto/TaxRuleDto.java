package com.fms.hr_crm.platform.billing.dto;

import com.fms.hr_crm.platform.billing.TaxRule;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Tax for customers in a country, e.g. India, GST, 18. */
public record TaxRuleDto(@NotBlank @Size(max = 100) String country,
                         @NotBlank @Size(max = 40) String taxName,
                         @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal rate) {

    public static TaxRuleDto from(TaxRule r) {
        return new TaxRuleDto(r.getCountry(), r.getTaxName(), r.getRate());
    }
}

package com.fms.hr_crm.platform.billing.dto;

import com.fms.hr_crm.platform.billing.BillingSettings;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Billing settings as platform staff see and edit them. */
public record BillingSettingsDto(
        @Size(max = 100) @Pattern(regexp = "^$|[A-Za-z0-9.\\-_]{2,}@[A-Za-z]{2,}", message = "must look like name@bank")
        String upiId,
        @Size(max = 100) String payeeName,
        boolean qrEnabled,
        @Min(0) @Max(90) int graceDays,
        @Min(1) @Max(365) int expireAfterDays,
        @Min(0) @Max(60) int renewalNoticeDays,
        @Min(0) @Max(30) int trialNoticeDays,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9\\-]{1,20}") String invoicePrefix,
        @Size(max = 200) String sellerName,
        @Size(max = 500) String sellerAddress,
        @Size(max = 50) String sellerTaxId
) {
    public static BillingSettingsDto from(BillingSettings s) {
        return new BillingSettingsDto(s.getUpiId(), s.getPayeeName(), s.isQrEnabled(), s.getGraceDays(),
                s.getExpireAfterDays(), s.getRenewalNoticeDays(), s.getTrialNoticeDays(), s.getInvoicePrefix(),
                s.getSellerName(), s.getSellerAddress(), s.getSellerTaxId());
    }
}

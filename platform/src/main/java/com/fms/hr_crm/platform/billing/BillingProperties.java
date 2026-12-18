package com.fms.hr_crm.platform.billing;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.billing.*}: starting values of the billing settings (platform staff change them on the Billing settings
 * screen afterwards) and the daily billing job.
 */
@ConfigurationProperties(prefix = "app.billing")
public record BillingProperties(String upiId, String payeeName, String sellerName, String sellerAddress,
                                String sellerTaxId, Integer graceDays, Integer expireAfterDays,
                                Integer renewalNoticeDays, Integer trialNoticeDays, String invoicePrefix) {
}

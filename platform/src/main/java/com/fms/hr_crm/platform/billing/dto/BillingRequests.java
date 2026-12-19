package com.fms.hr_crm.platform.billing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Request bodies of the platform billing API. */
public final class BillingRequests {

    private BillingRequests() {}

    public record Reason(@NotBlank @Size(max = 300) String reason) {}

    public record Discount(@NotNull @DecimalMin("0") BigDecimal amount, @NotBlank @Size(max = 200) String reason) {}

    public record IssueInvoice(@NotBlank String plan, String billingCycle) {}
}

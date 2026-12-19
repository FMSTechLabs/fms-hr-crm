package com.fms.hr_crm.tenant.billing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Request bodies of the tenant billing API. */
public final class BillingRequests {

    private BillingRequests() {}

    public record ChoosePlan(@NotBlank @Size(max = 30) String plan, String billingCycle) {}

    public record ReportPayment(@NotBlank @Size(max = 40) String reference, @NotNull LocalDate paidOn) {}
}

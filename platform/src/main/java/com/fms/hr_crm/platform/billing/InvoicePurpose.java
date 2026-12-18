package com.fms.hr_crm.platform.billing;

public enum InvoicePurpose {
    /** First payment, or paying again after a trial or after the subscription ended. */
    NEW_SUBSCRIPTION,
    /** The next period of the same plan. */
    RENEWAL,
    /** Moving to another plan or billing cycle. */
    PLAN_CHANGE
}

package com.fms.hr_crm.platform.billing;

public enum InvoiceStatus {
    /** Issued, waiting for the customer to pay. */
    AWAITING_PAYMENT,
    PAID,
    /** Replaced or withdrawn before it was paid. */
    VOID,
    /** Paid, then the money was returned. */
    REFUNDED
}

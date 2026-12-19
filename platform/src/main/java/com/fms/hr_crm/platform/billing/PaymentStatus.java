package com.fms.hr_crm.platform.billing;

public enum PaymentStatus {
    /** The customer says they paid; platform staff check the bank statement. */
    PENDING_VERIFICATION,
    CONFIRMED,
    REJECTED,
    REFUNDED
}

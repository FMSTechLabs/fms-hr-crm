package com.fms.hr_crm.platform.account;

/** Where a customer's request stands. OPEN and IN_PROGRESS are still open. */
public enum AccountRequestStatus {
    OPEN,
    IN_PROGRESS,
    RESOLVED,
    /** Taken back by the customer. */
    WITHDRAWN;

    public boolean isOpen() {
        return this == OPEN || this == IN_PROGRESS;
    }
}

package com.fms.hr_crm.platform.account;

/** What a customer asks the platform team for. */
public enum AccountRequestType {
    SUPPORT,
    /** A copy of all the agency's data. */
    DATA_EXPORT,
    /** Closing the agency's account at the end of the paid period. */
    CANCELLATION
}

package com.fms.hr_crm.auth.entity;

/** Login status. INVITED: created by an invitation that is not accepted yet; cannot sign in. */
public enum UserStatus {
    INVITED,
    ACTIVE,
    SUSPENDED,
    INACTIVE
}

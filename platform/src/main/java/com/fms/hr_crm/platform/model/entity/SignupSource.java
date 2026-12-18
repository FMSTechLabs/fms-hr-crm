package com.fms.hr_crm.platform.model.entity;

/** How a tenant was created. */
public enum SignupSource {
    /** By platform staff, from the back office. */
    PLATFORM,
    /** By its customer, on the public registration page. */
    SELF_SIGN_UP
}

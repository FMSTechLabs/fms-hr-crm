package com.fms.hr_crm.auth.entity;

/** The result of one sign-in attempt, kept in the login history. */
public enum LoginOutcome {
    SUCCESS,
    WRONG_PASSWORD,
    UNKNOWN_EMAIL,
    /** Refused while locked out after too many failed attempts. */
    LOCKED_OUT,
    /** The account is not ACTIVE (invited, suspended, deactivated, …). */
    ACCOUNT_BLOCKED,
    /** The organisation is suspended or inactive, or the membership is not active. */
    ORGANISATION_BLOCKED
}

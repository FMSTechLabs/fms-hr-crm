package com.fms.hr_crm.auth.entity;

/** Why a login session was ended. Stored on the session for the user's session list and for audit. */
public enum SessionRevokeReason {
    LOGOUT,
    PASSWORD_CHANGED,
    PASSWORD_RESET,
    ACCOUNT_DISABLED,
    MEMBERSHIP_ENDED,
    REVOKED_BY_USER,
    REFRESH_TOKEN_REUSED
}

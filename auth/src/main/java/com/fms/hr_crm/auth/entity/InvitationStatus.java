package com.fms.hr_crm.auth.entity;

/** Where an invitation stands. An expired invitation stays PENDING; {@link UserInvitation#isExpired} tells. */
public enum InvitationStatus {
    PENDING,
    ACCEPTED,
    REVOKED
}

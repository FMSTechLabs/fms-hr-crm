package com.fms.hr_crm.auth.invitation;

/** The invitation link cannot be used: unknown, replaced, expired, revoked or already accepted. Answered with 410. */
public class InvitationUnavailableException extends RuntimeException {

    public InvitationUnavailableException(String message) {
        super(message);
    }
}

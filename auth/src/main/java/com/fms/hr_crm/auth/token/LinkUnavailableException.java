package com.fms.hr_crm.auth.token;

/** An emailed link cannot be used: unknown, replaced, expired, revoked or already used. Answered with 410. */
public class LinkUnavailableException extends RuntimeException {

    public LinkUnavailableException(String message) {
        super(message);
    }
}

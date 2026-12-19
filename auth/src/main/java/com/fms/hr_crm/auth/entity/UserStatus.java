package com.fms.hr_crm.auth.entity;

/**
 * Login status (§4.5). Only ACTIVE can sign in.
 * <ul>
 *   <li>INVITED: created by an invitation not accepted yet.</li>
 *   <li>PENDING_VERIFICATION: signed up on their own and has not confirmed their email yet (public sign-up).</li>
 *   <li>ACTIVE: can sign in.</li>
 *   <li>LOCKED: locked by platform support for security reasons (e.g. a suspected break-in) until support unlocks it.
 *       Repeated failed sign-ins only lock for a while and do not change the status.</li>
 *   <li>SUSPENDED: blocked for now by an admin (e.g. unpaid, under review); reversible, nothing is lost.</li>
 *   <li>DEACTIVATED: no longer works with the organisation; reversible by an admin, records stay.</li>
 *   <li>DELETED: removed for good. The login is anonymised and can never sign in again; records that point to
 *       the user stay for audit.</li>
 * </ul>
 */
public enum UserStatus {
    INVITED,
    PENDING_VERIFICATION,
    ACTIVE,
    LOCKED,
    SUSPENDED,
    DEACTIVATED,
    DELETED;

    /** Parses a status name; accepts the old name INACTIVE for DEACTIVATED. */
    public static UserStatus parse(String name) {
        return "INACTIVE".equals(name) ? DEACTIVATED : valueOf(name);
    }
}

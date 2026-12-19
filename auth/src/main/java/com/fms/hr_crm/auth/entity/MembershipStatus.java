package com.fms.hr_crm.auth.entity;

/**
 * Status of one identity's membership in one tenant.
 * <ul>
 *   <li>{@code INVITED}: created by an invitation that has not been accepted yet; no access</li>
 *   <li>{@code ACTIVE}: may sign in to the tenant</li>
 *   <li>{@code SUSPENDED}: blocked for now (for example by a tenant admin); can be reactivated</li>
 *   <li>{@code DEACTIVATED}: removed from the tenant (user deleted); kept for audit, can be reactivated</li>
 * </ul>
 * Losing a membership ends access to that tenant only; the identity and its other memberships are unaffected.
 */
public enum MembershipStatus {
    INVITED,
    ACTIVE,
    SUSPENDED,
    DEACTIVATED;

    /** The membership status that matches a login status set by a tenant admin. */
    public static MembershipStatus fromUserStatus(UserStatus status) {
        return switch (status) {
            case INVITED, PENDING_VERIFICATION -> INVITED;
            case ACTIVE, LOCKED -> ACTIVE;      // a lock is on the login, not on the membership
            case SUSPENDED -> SUSPENDED;
            case DEACTIVATED, DELETED -> DEACTIVATED;
        };
    }
}

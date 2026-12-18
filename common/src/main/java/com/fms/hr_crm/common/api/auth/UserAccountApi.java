package com.fms.hr_crm.common.api.auth;

/**
 * What the auth module offers other modules for managing logins (implemented in the auth module).
 * Callers run inside an authenticated request: the signed-in user is the one checked by auth
 * (for example only PLATFORM_ADMIN or a TENANT_ADMIN of the same tenant may register users).
 */
public interface UserAccountApi {

    /** Creates a login with a known password (seed data only; sends no email); returns the new auth user id. */
    RegisterUserResponse registerUser(RegisterUserRequest request);

    /**
     * Creates a login that cannot sign in yet and, after commit, emails an invitation link to activate it.
     * Refused if the email already has a login (409 when that login is still invited: resend instead).
     */
    InviteUserResponse inviteUser(InviteUserRequest request);

    /** Sends a new invitation link to a login that has not accepted yet; the previous link stops working. */
    InviteUserResponse resendInvitation(java.util.UUID userId);

    /**
     * Accepts a pending invitation with a known password, for seed data only (the local demo tenant). Real users
     * accept through the emailed link.
     */
    void acceptInvitationForSeed(java.util.UUID userId, String password);

    /** Withdraws the invitation of a login that has not accepted yet and removes that login. */
    void revokeInvitation(java.util.UUID userId);

    /** The auth user id of the login with this email, if there is one. */
    java.util.Optional<java.util.UUID> findUserIdByEmail(String email);

    /**
     * Soft-deletes a login: anonymised, can never sign in again, every session ended. Same caller rules as
     * {@link #setUserStatus}.
     */
    void deleteUser(java.util.UUID userId);

    /**
     * Changes a tenant user's role (a {@link com.fms.hr_crm.common.model.UserRole} name). Their sessions end so the new
     * role takes effect. Same caller rules as {@link #setUserStatus}; only an owner may give the owner role.
     */
    void setUserRole(java.util.UUID userId, String role);

    /** Sets a new password without the current one and signs the user out everywhere. */
    void adminResetPassword(ResetPasswordRequest request);

    /** Sets a suspended or inactive user back to ACTIVE. */
    void unlockUser(UnlockUserRequest request);

    /**
     * Sets a login's status (ACTIVE, SUSPENDED, DEACTIVATED; INACTIVE is read as DEACTIVATED). Anything but ACTIVE blocks the next login and refresh and signs the user out
     * everywhere. A PLATFORM_ADMIN may change any user; a TENANT_ADMIN only tenant users of their own tenant.
     */
    void setUserStatus(SetUserStatusRequest request);
}

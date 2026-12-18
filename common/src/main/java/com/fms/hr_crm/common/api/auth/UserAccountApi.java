package com.fms.hr_crm.common.api.auth;

/**
 * What the auth module offers other modules for managing logins (implemented in the auth module).
 * Callers run inside an authenticated request: the signed-in user is the one checked by auth
 * (for example only PLATFORM_ADMIN or a TENANT_ADMIN of the same tenant may register users).
 */
public interface UserAccountApi {

    /** Creates a login and sends the welcome email after commit; returns the new auth user id. */
    RegisterUserResponse registerUser(RegisterUserRequest request);

    /** The auth user id of the login with this email, if there is one. */
    java.util.Optional<java.util.UUID> findUserIdByEmail(String email);

    /** Sets a new password without the current one and signs the user out everywhere. */
    void adminResetPassword(ResetPasswordRequest request);

    /** Sets a suspended or inactive user back to ACTIVE. */
    void unlockUser(UnlockUserRequest request);

    /**
     * Sets a login's status. Anything but ACTIVE blocks the next login and refresh and signs the user out
     * everywhere. A PLATFORM_ADMIN may change any user; a TENANT_ADMIN only tenant users of their own tenant.
     */
    void setUserStatus(SetUserStatusRequest request);
}

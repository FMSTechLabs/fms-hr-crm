package com.fms.hr_crm.auth.invitation;

import com.fms.hr_crm.common.model.UserRole;

import java.time.LocalDateTime;

/**
 * An invitation was created or resent; after commit its email goes out. Carries the token, which exists nowhere
 * else, so {@link #toString()} masks it.
 *
 * @param workspaceName the tenant's name; NULL for platform staff
 */
public record InvitationSentEvent(String email, String firstName, String workspaceName, UserRole role,
                                  String token, LocalDateTime expiresAt, boolean activation) {

    /** An invitation to join an existing workspace (not the activation of a new organisation's owner). */
    public InvitationSentEvent(String email, String firstName, String workspaceName, UserRole role, String token,
                               LocalDateTime expiresAt) {
        this(email, firstName, workspaceName, role, token, expiresAt, false);
    }

    @Override
    public String toString() {
        return "InvitationSentEvent[email=" + email + ", role=" + role + ", workspace=" + workspaceName
                + ", expiresAt=" + expiresAt + ", token=***]";
    }
}

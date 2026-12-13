package com.fms.hr_crm.auth.event;

import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.common.model.UserRole;

/**
 * Published inside the registration transaction; listeners act on it only after commit.
 * Carries the temporary password so the welcome email can include it. It is never logged:
 * {@link #toString()} masks it.
 */
public record UserCreatedEvent(
        String email,
        String firstName,
        String lastName,
        UserRole role,
        UserType userType,
        String tenantName,
        String temporaryPassword,
        boolean mustChangePassword,
        String createdBy) {

    @Override
    public String toString() {
        return "UserCreatedEvent[email=" + email + ", role=" + role + ", userType=" + userType
                + ", tenantName=" + tenantName + ", createdBy=" + createdBy + ", temporaryPassword=***]";
    }
}

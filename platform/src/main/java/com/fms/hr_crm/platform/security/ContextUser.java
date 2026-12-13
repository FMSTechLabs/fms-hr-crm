package com.fms.hr_crm.platform.security;

import lombok.Getter;

import java.security.Principal;
import java.util.UUID;

/**
 * Populated from the JWT on every authenticated request.
 * Stored as the principal in the Spring SecurityContext and injected into
 * controller methods via {@code @AuthenticationPrincipal ContextUser user}.
 */
@Getter
public class ContextUser implements Principal {

    private final UUID userId;
    private final String email;
    private final String role;
    private final UUID tenantId;   // null for PLATFORM users
    private final String userType; // "PLATFORM" | "TENANT"

    public ContextUser(UUID userId, String email, String role, UUID tenantId, String userType) {
        this.userId   = userId;
        this.email    = email;
        this.role     = role;
        this.tenantId = tenantId;
        this.userType = userType;
    }

    /** Required by {@link Principal} — returns the user's email address. */
    @Override
    public String getName() {
        return email;
    }

    public boolean isPlatformUser() {
        return "PLATFORM".equals(userType);
    }

    public boolean isTenantUser() {
        return "TENANT".equals(userType);
    }

    @Override
    public String toString() {
        return "ContextUser{email='" + email + "', role='" + role + "', userType='" + userType + "'}";
    }
}

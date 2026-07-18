package com.fms.hr_crm.tenant.security;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.security.Principal;
import java.util.UUID;

/**
 * Populated from the JWT on every authenticated request and stored in the SecurityContext.
 * Inject into controllers via {@code @AuthenticationPrincipal ContextUser currentUser}.
 */
@Getter
@RequiredArgsConstructor
public class TenantUser implements Principal {

    private final UUID   userId;
    private final String email;
    private final String role;
    private final UUID   tenantId;
    private final String userType;   // "PLATFORM" | "TENANT"

    @Override
    public String getName() { return email; }

    public boolean isTenantAdmin() { return "TENANT_ADMIN".equals(role); }
    public boolean isAgent()       { return "RECRUITER".equals(role) || "AGENT".equals(role); }
    public boolean isViewer()      { return "VIEWER".equals(role); }
}

package com.fms.hr_crm.tenant.security;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import lombok.Getter;

import java.security.Principal;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Populated from the JWT on every authenticated request and stored in the SecurityContext.
 * Inject into controllers via {@code @AuthenticationPrincipal TenantUser currentUser}.
 */
@Getter
public class TenantUser implements Principal {

    private final UUID   userId;
    private final String email;
    private final String role;
    private final UUID   tenantId;
    private final String userType;   // "PLATFORM" | "TENANT"
    private final TenantAccess access;

    public TenantUser(UUID userId, String email, String role, UUID tenantId, String userType, TenantAccess access) {
        this.userId = userId;
        this.email = email;
        this.role = role;
        this.tenantId = tenantId;
        this.userType = userType;
        this.access = access != null ? access
                : new TenantAccess(EnumSet.noneOf(Permission.class), DataScope.OWN, null, null);
    }

    @Override
    public String getName() { return email; }

    public boolean can(Permission permission) { return access.has(permission); }
    public Set<Permission> getPermissions()   { return access.permissions(); }
    public DataScope getDataScope()           { return access.dataScope(); }

    /** Sees only their own records (e.g. sales agents). */
    public boolean isLimitedToOwnRecords()    { return access.dataScope() == DataScope.OWN; }
}

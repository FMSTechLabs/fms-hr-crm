package com.fms.hr_crm.common.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Roles of every user (platform and tenant); the auth module stores them and puts them in the access token.
 * What each role may do is in {@link com.fms.hr_crm.common.security.RolePermissions}.
 */
public enum UserRole {
    // Platform (SaaS operator)
    PLATFORM_ADMIN,
    /** Was PLATFORM_AGENT. Helps customers: views tenants, resets passwords, unlocks users. */
    PLATFORM_SUPPORT,
    PLATFORM_FINANCE,
    PLATFORM_VIEWER,
    // Tenant (customer organisation)
    /** The tenant's first admin; at least one active owner always remains. */
    TENANT_OWNER,
    TENANT_ADMIN,
    SALES_MANAGER,
    /** Was TENANT_AGENT. */
    SALES_AGENT,
    FINANCE_USER,
    TENANT_VIEWER;

    public static final Set<UserRole> PLATFORM_ROLES =
            EnumSet.of(PLATFORM_ADMIN, PLATFORM_SUPPORT, PLATFORM_FINANCE, PLATFORM_VIEWER);
    public static final Set<UserRole> TENANT_ROLES =
            EnumSet.of(TENANT_OWNER, TENANT_ADMIN, SALES_MANAGER, SALES_AGENT, FINANCE_USER, TENANT_VIEWER);

    public boolean isPlatformRole() {
        return PLATFORM_ROLES.contains(this);
    }

    /** Parses a role name; accepts the retired names TENANT_AGENT and PLATFORM_AGENT. */
    public static UserRole parse(String name) {
        return switch (name) {
            case "TENANT_AGENT" -> SALES_AGENT;
            case "PLATFORM_AGENT" -> PLATFORM_SUPPORT;
            default -> valueOf(name);
        };
    }
}

package com.fms.hr_crm.tenant.model.enums;

/**
 * A person's built-in role in the tenant. Maps one to one to the login role (see {@code RoleMapper}): OWNER is
 * TENANT_OWNER, MANAGER is SALES_MANAGER, AGENT is SALES_AGENT, FINANCE is FINANCE_USER.
 */
public enum TenantUserRole {
    OWNER,
    ADMIN,
    MANAGER,
    AGENT,
    FINANCE,
    VIEWER;

    /** Owners and admins manage the organisation. */
    public boolean managesOrganisation() {
        return this == OWNER || this == ADMIN;
    }
}

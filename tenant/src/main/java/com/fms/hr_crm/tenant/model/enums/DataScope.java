package com.fms.hr_crm.tenant.model.enums;

/** Which records a user sees (record-level rule). */
public enum DataScope {
    /** Every record of the tenant. */
    ALL,
    /** Records assigned to anyone in the user's team, and to the user. */
    TEAM,
    /** Only records assigned to the user. */
    OWN;

    /** The default for a built-in role. */
    public static DataScope defaultFor(TenantUserRole role) {
        return switch (role) {
            case MANAGER -> TEAM;
            case AGENT -> OWN;
            default -> ALL;
        };
    }
}

package com.fms.hr_crm.common.security;

import java.util.EnumSet;
import java.util.Set;

/**
 * Everything a user may be allowed to do. Endpoints check these (as Spring authorities with the same name), never
 * role names, so roles can change and tenants can define their own.
 */
public enum Permission {
    // Tenant
    USERS_VIEW, USERS_CREATE, USERS_UPDATE, USERS_DELETE,
    ROLES_MANAGE,
    TEAMS_MANAGE,
    LEADS_VIEW, LEADS_CREATE, LEADS_UPDATE, LEADS_DELETE, LEADS_ASSIGN,
    CLIENTS_VIEW, CLIENTS_MANAGE,
    PROPERTIES_VIEW, PROPERTIES_MANAGE,
    APPOINTMENTS_VIEW, APPOINTMENTS_MANAGE,
    DEALS_VIEW, DEALS_MANAGE,
    TASKS_VIEW, TASKS_MANAGE,
    REPORTS_VIEW, REPORTS_EXPORT,
    AI_CALLS_CREATE, AI_CALLS_VIEW, AI_TRANSCRIPTS_VIEW, AI_SETTINGS_MANAGE,
    BILLING_VIEW, BILLING_MANAGE,
    COMPANY_SETTINGS_VIEW, COMPANY_SETTINGS_MANAGE,
    // Platform
    TENANTS_VIEW, TENANTS_MANAGE,
    SUBSCRIPTIONS_MANAGE,
    PLATFORM_USERS_MANAGE,
    SUPPORT_ACTIONS,
    AUDIT_VIEW,
    PLATFORM_REPORTS_VIEW;

    public static final Set<Permission> PLATFORM = EnumSet.range(TENANTS_VIEW, PLATFORM_REPORTS_VIEW);
    public static final Set<Permission> TENANT = EnumSet.complementOf(EnumSet.copyOf(PLATFORM));

    /** Tenant permissions a tenant may give to its own custom roles. */
    public static boolean isTenantPermission(Permission permission) {
        return TENANT.contains(permission);
    }
}

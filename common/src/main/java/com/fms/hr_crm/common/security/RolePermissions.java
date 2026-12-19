package com.fms.hr_crm.common.security;

import com.fms.hr_crm.common.model.UserRole;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.fms.hr_crm.common.security.Permission.*;

/** The default permissions of each built-in role. Tenants can define custom roles on top (tenant module). */
public final class RolePermissions {

    private static final Map<UserRole, Set<Permission>> DEFAULTS = new EnumMap<>(UserRole.class);

    static {
        var viewTenantData = EnumSet.of(LEADS_VIEW, CLIENTS_VIEW, PROPERTIES_VIEW, APPOINTMENTS_VIEW, DEALS_VIEW,
                TASKS_VIEW, REPORTS_VIEW, COMPANY_SETTINGS_VIEW);
        var salesWork = EnumSet.copyOf(viewTenantData);
        salesWork.addAll(EnumSet.of(LEADS_CREATE, LEADS_UPDATE, CLIENTS_MANAGE, PROPERTIES_MANAGE,
                APPOINTMENTS_MANAGE, DEALS_MANAGE, TASKS_MANAGE, AI_CALLS_CREATE, AI_CALLS_VIEW, AI_TRANSCRIPTS_VIEW));
        var manager = EnumSet.copyOf(salesWork);
        manager.addAll(EnumSet.of(LEADS_ASSIGN, LEADS_DELETE, USERS_VIEW, REPORTS_EXPORT));
        var admin = EnumSet.copyOf(Permission.TENANT);
        admin.removeAll(EnumSet.of(BILLING_MANAGE));
        var finance = EnumSet.of(BILLING_VIEW, BILLING_MANAGE, REPORTS_VIEW, REPORTS_EXPORT, DEALS_VIEW,
                COMPANY_SETTINGS_VIEW);

        DEFAULTS.put(UserRole.TENANT_OWNER, EnumSet.copyOf(Permission.TENANT));
        DEFAULTS.put(UserRole.TENANT_ADMIN, admin);
        DEFAULTS.put(UserRole.SALES_MANAGER, manager);
        DEFAULTS.put(UserRole.SALES_AGENT, salesWork);
        DEFAULTS.put(UserRole.FINANCE_USER, finance);
        DEFAULTS.put(UserRole.TENANT_VIEWER, viewTenantData);

        DEFAULTS.put(UserRole.PLATFORM_ADMIN, EnumSet.copyOf(Permission.PLATFORM));
        DEFAULTS.put(UserRole.PLATFORM_SUPPORT, EnumSet.of(TENANTS_VIEW, SUPPORT_ACTIONS, AUDIT_VIEW, PLATFORM_REPORTS_VIEW));
        DEFAULTS.put(UserRole.PLATFORM_FINANCE, EnumSet.of(TENANTS_VIEW, SUBSCRIPTIONS_MANAGE, PLATFORM_REPORTS_VIEW));
        DEFAULTS.put(UserRole.PLATFORM_VIEWER, EnumSet.of(TENANTS_VIEW, PLATFORM_REPORTS_VIEW));
        DEFAULTS.replaceAll((role, permissions) -> Collections.unmodifiableSet(permissions));
    }

    private RolePermissions() {
    }

    public static Set<Permission> of(UserRole role) {
        return role == null ? Set.of() : DEFAULTS.getOrDefault(role, Set.of());
    }

    /** By role name, as carried in the access token; unknown names get nothing. */
    public static Set<Permission> of(String roleName) {
        try {
            return roleName == null ? Set.of() : of(UserRole.parse(roleName));
        } catch (IllegalArgumentException e) {
            return Set.of();
        }
    }
}

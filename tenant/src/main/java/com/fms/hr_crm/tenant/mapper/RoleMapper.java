package com.fms.hr_crm.tenant.mapper;

import com.fms.hr_crm.common.model.UserRole;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import org.springframework.stereotype.Component;

/** Between the tenant profile role and the login role. */
@Component
public class RoleMapper {

    public UserRole toUserRole(TenantUserRole tenantUserRole) {
        if (tenantUserRole == null) {
            return null;
        }
        return switch (tenantUserRole) {
            case OWNER -> UserRole.TENANT_OWNER;
            case ADMIN -> UserRole.TENANT_ADMIN;
            case MANAGER -> UserRole.SALES_MANAGER;
            case AGENT -> UserRole.SALES_AGENT;
            case FINANCE -> UserRole.FINANCE_USER;
            case VIEWER -> UserRole.TENANT_VIEWER;
        };
    }

    /** The profile role for a login role name from the access token; null for non-tenant roles. */
    public TenantUserRole fromUserRole(String userRole) {
        if (userRole == null) {
            return null;
        }
        return switch (UserRole.parse(userRole)) {
            case TENANT_OWNER -> TenantUserRole.OWNER;
            case TENANT_ADMIN -> TenantUserRole.ADMIN;
            case SALES_MANAGER -> TenantUserRole.MANAGER;
            case SALES_AGENT -> TenantUserRole.AGENT;
            case FINANCE_USER -> TenantUserRole.FINANCE;
            case TENANT_VIEWER -> TenantUserRole.VIEWER;
            default -> null;
        };
    }
}

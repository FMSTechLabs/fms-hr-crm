package com.fms.hr_crm.tenant.mapper;

import com.fms.hr_crm.common.model.UserRole;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import org.springframework.stereotype.Component;

@Component
public class RoleMapper {

    public UserRole toUserRole(TenantUserRole tenantUserRole){
        if (tenantUserRole == null) {
            return null;
        }

        return switch (tenantUserRole) {
            case ADMIN -> UserRole.TENANT_ADMIN;
            case AGENT -> UserRole.TENANT_AGENT;
            case VIEWER -> UserRole.TENANT_VIEWER;
        };
    }
}

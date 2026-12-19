package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.entity.CustomRole;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;

import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

public record CustomRoleResponse(UUID id, String name, String description, TenantUserRole baseRole,
                                 Set<Permission> permissions, DataScope dataScope) {

    public static CustomRoleResponse from(CustomRole role) {
        return new CustomRoleResponse(role.getId(), role.getName(), role.getDescription(), role.getBaseRole(),
                new TreeSet<>(role.getPermissions()), role.getDataScope());
    }
}

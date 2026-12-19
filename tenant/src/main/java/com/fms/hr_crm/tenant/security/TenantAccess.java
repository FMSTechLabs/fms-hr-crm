package com.fms.hr_crm.tenant.security;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.enums.DataScope;

import java.util.Set;
import java.util.UUID;

/**
 * What a signed-in tenant user may do and see: permissions (from the role, narrowed by a custom role) and the
 * record scope.
 *
 * @param teamId       the user's team, for {@link DataScope#TEAM}; may be null
 * @param customRoleId null when the user has only a built-in role
 */
public record TenantAccess(Set<Permission> permissions, DataScope dataScope, UUID teamId, UUID customRoleId) {

    public boolean has(Permission permission) {
        return permissions.contains(permission);
    }
}

package com.fms.hr_crm.tenant.model.dto.request;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * A custom role: a name, the built-in role it narrows, the permissions it keeps (a subset of the base role's) and
 * which records its users see (never wider than the base role's).
 */
public record CustomRoleRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @NotNull TenantUserRole baseRole,
        @NotNull Set<Permission> permissions,
        DataScope dataScope) {
}

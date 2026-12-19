package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;

import java.util.List;
import java.util.Set;

/** Every tenant permission, and what each built-in role gets by default. */
public record RoleCatalogueResponse(List<Permission> permissions, List<BuiltInRole> roles) {

    public record BuiltInRole(TenantUserRole role, String loginRole, Set<Permission> permissions, DataScope dataScope) {}
}

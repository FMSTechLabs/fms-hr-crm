package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.enums.DataScope;

import java.util.Set;
import java.util.UUID;

/** What the signed-in user may do, for permission-aware screens. */
public record MyAccessResponse(String role, Set<Permission> permissions, DataScope dataScope, UUID customRoleId) {
}

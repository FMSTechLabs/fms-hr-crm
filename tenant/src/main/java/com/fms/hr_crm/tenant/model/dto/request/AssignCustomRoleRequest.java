package com.fms.hr_crm.tenant.model.dto.request;

import java.util.UUID;

/** {@code customRoleId} null removes the custom role, so the user has their built-in role's permissions. */
public record AssignCustomRoleRequest(UUID customRoleId) {
}

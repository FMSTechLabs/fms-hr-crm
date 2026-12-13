package com.fms.hr_crm.tenant.model.dto.request;

import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.model.enums.UserStatus;

import java.util.UUID;

public record UpdateUserRequest(
        String firstName,
        String lastName,
        TenantUserRole role,
        UserStatus status,
        UUID teamId
) {}

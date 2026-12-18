package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.model.enums.UserStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record UserResponse(
        UUID id,
        UUID tenantId,
        UUID authUserId,
        String firstName,
        String lastName,
        String email,
        TenantUserRole role,
        UserStatus status,
        UUID teamId,
        LocalDateTime createdAt,
        UUID customRoleId
) {
    public static UserResponse from(TenantUser tenantUser) {
        return new UserResponse(tenantUser.getId(), tenantUser.getTenantId(), tenantUser.getAuthUserId(), tenantUser.getFirstName(), tenantUser.getLastName(),
                tenantUser.getEmail(), tenantUser.getRole(), tenantUser.getStatus(), tenantUser.getTeamId(), tenantUser.getCreatedAt(),
                tenantUser.getCustomRoleId());
    }
}

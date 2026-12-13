package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.common.api.auth.RegisterUserRequest;
import com.fms.hr_crm.common.model.UserType;
import com.fms.hr_crm.tenant.mapper.RoleMapper;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Encapsulates all user-provisioning calls to the auth module (through {@link UserAccountApi}).
 * Services call this instead of building {@link RegisterUserRequest} inline.
 * Role strings match the auth-service's UserRole enum values.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthProvisionService {

    private final UserAccountApi userAccountApi;
    private final RoleMapper roleMapper;

    /**
     * Creates the auth-service login for a tenant user.
     *
     * @return the new auth user id (the {@code userId} that appears in the user's JWT)
     */
    public UUID createTenantUser(UUID tenantId, TenantUser tenantUser, String password) {
        log.info("Provisioning user {} for tenant {}", tenantUser.getEmail(), tenantId);
        var response = userAccountApi.registerUser(new RegisterUserRequest(
                tenantUser.getEmail(),
                password,
                tenantUser.getFirstName(),
                tenantUser.getLastName(),
                roleMapper.toUserRole(tenantUser.getRole()).name(),
                UserType.TENANT.name(),
                tenantId,
                null
        ));
        return response != null ? response.userId() : null;
    }


}

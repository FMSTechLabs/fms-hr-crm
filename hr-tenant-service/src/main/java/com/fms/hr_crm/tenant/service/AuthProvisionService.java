package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.client.auth.AuthServiceClient;
import com.fms.hr_crm.common.client.auth.RegisterUserRequest;
import com.fms.hr_crm.common.model.UserType;
import com.fms.hr_crm.tenant.mapper.RoleMapper;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Encapsulates all user-provisioning calls to hr-auth-service.
 * Services call this instead of building {@link RegisterUserRequest} inline.
 * Role strings match the auth-service's UserRole enum values.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthProvisionService {

    private final AuthServiceClient authServiceClient;
    private final RoleMapper roleMapper;

    /**
     * Provisions a RECRUITER user (agent) for a tenant.
     */
    public void createTenantUser(UUID tenantId, TenantUser tenantUser, String password) {
        log.info("Provisioning user {} for tenant {}", tenantUser.getEmail(), tenantId);
        authServiceClient.registerUser(new RegisterUserRequest(
                tenantUser.getEmail(),
                password,
                tenantUser.getFirstName(),
                tenantUser.getLastName(),
                roleMapper.toUserRole(tenantUser.getRole()).name(),
                UserType.TENANT.name(),
                tenantId
        ));
    }


}

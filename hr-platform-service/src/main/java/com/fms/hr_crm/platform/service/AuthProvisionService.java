package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.client.auth.AuthServiceClient;
import com.fms.hr_crm.common.client.auth.RegisterUserRequest;
import com.fms.hr_crm.common.model.UserType;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.TenantAdminRequest;
import com.fms.hr_crm.common.model.UserRole;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Encapsulates all user-provisioning calls to hr-auth-service.
 * Services call this instead of building {@link RegisterUserRequest} inline.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthProvisionService {

    private final AuthServiceClient authServiceClient;

    /**
     * Provisions the initial TENANT_ADMIN when a new tenant is created.
     */
    public void createFirstAdmin(UUID tenantId,  CreateTenantRequest request) {
        log.info("Provisioning first admin {} for tenant {}", request.adminEmail(), tenantId);
        authServiceClient.registerUser(new RegisterUserRequest(
                request.adminEmail(),
                request.adminPassword(),
                request.adminFirstName(),
                request.adminLastName(),
                UserRole.TENANT_ADMIN.name(),
                UserType.TENANT.name(),
                tenantId
        ));
    }

    /**
     * Provisions an additional TENANT_ADMIN for an existing tenant.
     */
    public void createTenantAdmin(UUID tenantId, TenantAdminRequest request) {
        log.info("Provisioning admin {} for tenant {}", request.email(), tenantId);
        authServiceClient.registerUser(new RegisterUserRequest(
                request.email(),
                request.password(),
                request.firstName(),
                request.lastName(),
                UserRole.TENANT_ADMIN.name(),
                UserType.TENANT.name(),
                tenantId
        ));
    }

}

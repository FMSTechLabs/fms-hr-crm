package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.common.api.auth.RegisterUserRequest;
import com.fms.hr_crm.common.model.UserRole;
import com.fms.hr_crm.common.model.UserType;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.TenantAdminRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Encapsulates all user-provisioning calls to the auth module (through {@link UserAccountApi}).
 * Services call this instead of building {@link RegisterUserRequest} inline.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthProvisionService {

    private final UserAccountApi userAccountApi;

    /**
     * Provisions the initial TENANT_ADMIN when a new tenant is created.
     *
     * @return the new auth user id
     */
    public UUID createFirstAdmin(UUID tenantId, CreateTenantRequest request) {
        return createFirstAdmin(tenantId, request.name(), request.adminEmail(), request.adminPassword(),
                request.adminFirstName(), request.adminLastName());
    }

    /**
     * Provisions the initial TENANT_ADMIN of a tenant being provisioned (the welcome email names the tenant).
     *
     * @return the new auth user id
     */
    public UUID createFirstAdmin(UUID tenantId, String tenantName, String email, String password,
                                 String firstName, String lastName) {
        log.info("Provisioning first admin {} for tenant {}", email, tenantId);
        return register(tenantId, email, password, firstName, lastName, tenantName);
    }

    /**
     * Provisions an additional TENANT_ADMIN for an existing tenant.
     *
     * @return the new auth user id
     */
    public UUID createTenantAdmin(UUID tenantId, TenantAdminRequest request) {
        log.info("Provisioning admin {} for tenant {}", request.email(), tenantId);
        return register(tenantId, request.email(), request.password(),
                request.firstName(), request.lastName(), null);
    }

    private UUID register(UUID tenantId, String email, String password, String firstName, String lastName,
                          String tenantName) {
        var response = userAccountApi.registerUser(new RegisterUserRequest(
                email, password, firstName, lastName,
                UserRole.TENANT_ADMIN.name(), UserType.TENANT.name(), tenantId, tenantName));
        return response != null ? response.userId() : null;
    }
}

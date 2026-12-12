package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.client.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.client.tenant.TenantServiceClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Creates the tenant-service profile (tenant_users row) for admins that platform-service provisions,
 * so they show up in their tenant's Users list and counts.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantUserProvisionService {

    private static final String ADMIN_ROLE = "ADMIN";

    private final TenantServiceClient tenantServiceClient;

    /**
     * Best effort: the login already exists, so a failure here is logged and not rethrown.
     */
    public void provisionAdminProfile(UUID tenantId, UUID authUserId,
                                      String email, String firstName, String lastName) {
        try {
            tenantServiceClient.provisionTenantUser(new ProvisionTenantUserRequest(
                    tenantId, authUserId, email, firstName, lastName, ADMIN_ROLE));
            log.info("Tenant profile created for admin {} in tenant {}", email, tenantId);
        } catch (Exception ex) {
            log.warn("Could not create tenant profile for admin {} in tenant {}: {}",
                    email, tenantId, ex.getMessage());
        }
    }
}

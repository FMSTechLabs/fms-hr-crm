package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.api.tenant.TenantUserApi;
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

    private static final String OWNER_ROLE = "OWNER";
    private static final String ADMIN_ROLE = "ADMIN";

    private final TenantUserApi tenantUserApi;

    /**
     * Creates the first admin's tenant profile (as the tenant's owner), or does nothing if it exists. Failures are thrown, so tenant provisioning
     * can record and retry them.
     */
    public void createAdminProfile(UUID tenantId, UUID authUserId, String email, String firstName, String lastName) {
        tenantUserApi.provisionTenantUser(new ProvisionTenantUserRequest(
                tenantId, authUserId, email, firstName, lastName, OWNER_ROLE, true));
        log.info("Tenant profile created for owner {} in tenant {}", email, tenantId);
    }

    /**
     * Best effort: the login already exists, so a failure here is logged and not rethrown.
     */
    public void provisionAdminProfile(UUID tenantId, UUID authUserId,
                                      String email, String firstName, String lastName) {
        try {
            tenantUserApi.provisionTenantUser(new ProvisionTenantUserRequest(
                    tenantId, authUserId, email, firstName, lastName, ADMIN_ROLE, true));
            log.info("Tenant profile created for admin {} in tenant {}", email, tenantId);
        } catch (Exception ex) {
            log.warn("Could not create tenant profile for admin {} in tenant {}: {}",
                    email, tenantId, ex.getMessage());
        }
    }
}

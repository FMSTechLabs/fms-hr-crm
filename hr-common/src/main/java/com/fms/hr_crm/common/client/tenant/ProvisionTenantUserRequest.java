package com.fms.hr_crm.common.client.tenant;

import java.util.UUID;

/**
 * Creates the tenant-service profile row for a user whose login already exists in auth-service
 * (for example the first TENANT_ADMIN created by platform-service).
 *
 * @param role tenant-service role name: ADMIN, AGENT or VIEWER
 */
public record ProvisionTenantUserRequest(
        UUID tenantId,
        UUID authUserId,
        String email,
        String firstName,
        String lastName,
        String role
) {}

package com.fms.hr_crm.common.api.tenant;

import java.util.UUID;

/**
 * Creates the tenant module profile row for a user whose login already exists in the auth module
 * (for example the first TENANT_ADMIN created by the platform module).
 *
 * @param role    tenant module role name: ADMIN, AGENT or VIEWER
 * @param invited whether the login is still an invitation; the profile then waits as INVITED until it is accepted
 */
public record ProvisionTenantUserRequest(
        UUID tenantId,
        UUID authUserId,
        String email,
        String firstName,
        String lastName,
        String role,
        boolean invited
) {}

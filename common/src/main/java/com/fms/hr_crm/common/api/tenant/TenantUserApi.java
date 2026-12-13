package com.fms.hr_crm.common.api.tenant;

/**
 * What the tenant module offers other modules (implemented in the tenant module).
 * Used by platform to create the tenant profile of the admins it provisions.
 */
public interface TenantUserApi {

    void provisionTenantUser(ProvisionTenantUserRequest request);
}

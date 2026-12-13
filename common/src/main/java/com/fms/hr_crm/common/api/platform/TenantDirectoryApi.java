package com.fms.hr_crm.common.api.platform;

import java.util.UUID;

/**
 * What the platform module offers other modules about tenants (implemented in the platform module).
 * Used by auth to block logins of suspended tenants and by tenant to enforce licence limits.
 */
public interface TenantDirectoryApi {

    TenantStatusResponse getTenantStatus(UUID tenantId);

    /** Licence limits (max recruiters / viewers) used when a tenant admin adds users. */
    TenantLicenseResponse getTenantLicense(UUID tenantId);
}

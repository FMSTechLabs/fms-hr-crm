package com.fms.hr_crm.common.api.platform;

import java.util.UUID;

/**
 * Minimal tenant status payload returned by {@link TenantDirectoryApi}.
 * Carries what the auth module needs to decide whether to allow login, and the tenant's name for emails.
 */
public record TenantStatusResponse(UUID tenantId, String status, String name) {

    public TenantStatusResponse(UUID tenantId, String status) {
        this(tenantId, status, null);
    }

    public boolean isSuspended() {
        return "SUSPENDED".equals(status);
    }

    public boolean isInactive() {
        return "INACTIVE".equals(status);
    }
}

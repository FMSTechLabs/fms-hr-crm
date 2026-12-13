package com.fms.hr_crm.common.api.platform;

import java.util.UUID;

/**
 * Minimal tenant status payload returned by {@link TenantDirectoryApi}.
 * Only carries what the auth module needs to decide whether to allow login.
 */
public record TenantStatusResponse(UUID tenantId, String status) {

    public boolean isSuspended() {
        return "SUSPENDED".equals(status);
    }

    public boolean isInactive() {
        return "INACTIVE".equals(status);
    }
}

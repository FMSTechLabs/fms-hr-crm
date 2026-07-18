package com.fms.hr_crm.common.client.platform;

import java.util.UUID;

/**
 * Minimal tenant status payload returned by the platform-service internal endpoint.
 * Only carries what auth-service needs to decide whether to allow login.
 */
public record TenantStatusResponse(UUID tenantId, String status) {

    public boolean isSuspended() {
        return "SUSPENDED".equals(status);
    }

    public boolean isInactive() {
        return "INACTIVE".equals(status);
    }
}

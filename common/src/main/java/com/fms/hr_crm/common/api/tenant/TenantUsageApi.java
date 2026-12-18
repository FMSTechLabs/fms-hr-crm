package com.fms.hr_crm.common.api.tenant;

import java.util.UUID;

/** Usage of one tenant, measured by the tenant module, for metering and reports in the platform module. */
public interface TenantUsageApi {

    TenantUsage usage(UUID tenantId);
}

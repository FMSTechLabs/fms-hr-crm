package com.fms.hr_crm.common.client.platform;

import java.util.UUID;

/**
 * Licence limits of a tenant, returned by the platform-service internal endpoint.
 * A null limit means "unlimited".
 */
public record TenantLicenseResponse(UUID tenantId, Integer maxRecruiters, Integer maxViewers) {

    public boolean recruiterLimitReached(long currentRecruiters) {
        return maxRecruiters != null && currentRecruiters >= maxRecruiters;
    }

    public boolean viewerLimitReached(long currentViewers) {
        return maxViewers != null && currentViewers >= maxViewers;
    }
}

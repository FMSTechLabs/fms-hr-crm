package com.fms.hr_crm.common.api.platform;

import java.util.UUID;

/**
 * Licence limits of a tenant, returned by {@link TenantDirectoryApi}.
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

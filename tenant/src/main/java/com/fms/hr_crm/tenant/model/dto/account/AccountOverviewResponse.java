package com.fms.hr_crm.tenant.model.dto.account;

import com.fms.hr_crm.common.api.platform.TenantAccountApi.Subscription;

/**
 * The account area's overview: subscription and usage against the plan's limits. Every number is counted from the
 * agency's data; a null limit means unlimited.
 *
 * @param storageUsedMb null until file storage is metered
 */
public record AccountOverviewResponse(
        Subscription subscription,
        long activeUsers,
        long pendingInvitations,
        long teamSeatsUsed,
        Integer teamSeatsLimit,
        long viewerSeatsUsed,
        Integer viewerSeatsLimit,
        long leads,
        long clients,
        long properties,
        long aiCallMinutesThisMonth,
        Long storageUsedMb,
        Long storageLimitMb
) {}

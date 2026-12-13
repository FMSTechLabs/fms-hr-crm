package com.fms.hr_crm.platform.model.dto;

public record PlatformStatsResponse(
        long totalTenants,
        long activeTenants,
        long suspendedTenants,
        long trialTenants,
        long totalUsers,
        long newTenantsThisMonth
) {}

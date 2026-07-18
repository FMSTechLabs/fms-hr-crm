package com.fms.hr_crm.platform.model.dto;

/**
 * Platform dashboard summary returned by GET /platform/dashboard.
 * totalRecruiters and totalCandidates are cross-service aggregates;
 * they require calls to auth-service and lead-service respectively (TODO).
 */
public record DashboardResponse(
        long totalTenants,
        long activeTenants,
        long suspendedTenants,
        long trialTenants,
        long inactiveTenants,
        long totalUsers,
        long newTenantsThisMonth
) {}
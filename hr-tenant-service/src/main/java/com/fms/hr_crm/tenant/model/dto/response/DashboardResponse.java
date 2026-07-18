package com.fms.hr_crm.tenant.model.dto.response;

public record DashboardResponse(
        long totalLeads,
        long totalClients,
        long totalProperties,
        long totalDeals,
        long openDeals,
        long closedDeals,
        long totalUsers
) {}

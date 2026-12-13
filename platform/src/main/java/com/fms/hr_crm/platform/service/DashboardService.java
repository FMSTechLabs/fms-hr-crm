package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.model.dto.DashboardResponse;
import com.fms.hr_crm.platform.model.dto.PlatformStatsResponse;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Aggregates platform-wide metrics for dashboard and stats endpoints.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardService {

    private final TenantRepository tenantRepository;

    /**
     * Full dashboard: tenant counts broken down by every status + total user count.
     */
    public DashboardResponse getDashboard() {
        log.debug("Building platform dashboard");
        var startOfMonth = LocalDateTime.now().withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        return new DashboardResponse(
                tenantRepository.count(),
                tenantRepository.countByStatus(TenantStatus.ACTIVE),
                tenantRepository.countByStatus(TenantStatus.SUSPENDED),
                tenantRepository.countByStatus(TenantStatus.TRIAL),
                tenantRepository.countByStatus(TenantStatus.INACTIVE),
                tenantRepository.sumUserCount(),
                tenantRepository.countByCreatedAtAfter(startOfMonth)
        );
    }

    /**
     * Lightweight stats — kept for backwards-compatibility with existing frontend consumers.
     */
    public PlatformStatsResponse getPlatformStats() {
        log.debug("Building platform stats");
        var startOfMonth = LocalDateTime.now().withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        return new PlatformStatsResponse(
                tenantRepository.count(),
                tenantRepository.countByStatus(TenantStatus.ACTIVE),
                tenantRepository.countByStatus(TenantStatus.SUSPENDED),
                tenantRepository.countByStatus(TenantStatus.TRIAL),
                tenantRepository.sumUserCount(),
                tenantRepository.countByCreatedAtAfter(startOfMonth)
        );
    }
}

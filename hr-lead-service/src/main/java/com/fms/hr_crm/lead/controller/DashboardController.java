package com.fms.hr_crm.lead.controller;

import com.fms.hr_crm.lead.model.dto.PipelineStats;
import com.fms.hr_crm.lead.security.UserPrincipal;
import com.fms.hr_crm.lead.service.LeadService;
import com.fms.hr_crm.lead.service.RecruiterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * REST API for the dashboard summary used by the React SPA.
 * Previously served a Thymeleaf view — now returns JSON.
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@Slf4j
public class DashboardController {

    private final LeadService      leadService;
    private final RecruiterService recruiterService;

    /**
     * GET /api/dashboard/stats
     * Returns pipeline statistics and recent recruiters for the dashboard.
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @AuthenticationPrincipal UserPrincipal user) {

        var tenantId = resolveTenant(user);
        log.debug("Loading dashboard stats for tenant {}", tenantId);

        var stats      = leadService.getPipelineStats(tenantId);
        var totalLeads = stats.countByStatus().values().stream().mapToLong(Long::longValue).sum();
        var recruiters = recruiterService.findAll(tenantId, PageRequest.of(0, 5));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("stats",      stats);
        body.put("totalLeads", totalLeads);
        body.put("recruiters", recruiters.getContent());
        body.put("totalRecruiters", recruiters.getTotalElements());

        log.info("Dashboard stats loaded for tenant {}: {} total leads", tenantId, totalLeads);
        return ResponseEntity.ok(body);
    }

    private UUID resolveTenant(UserPrincipal user) {
        return user != null ? user.getTenantId()
                            : UUID.fromString("00000000-0000-0000-0000-000000000001");
    }
}

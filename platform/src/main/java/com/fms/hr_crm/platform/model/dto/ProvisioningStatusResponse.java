package com.fms.hr_crm.platform.model.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Provisioning state of a tenant, for the platform Tenant → Provisioning view.
 *
 * @param status          IN_PROGRESS, SUCCEEDED or FAILED
 * @param steps           every step in order, with whether and when it completed
 * @param needsAdminPassword whether a retry must supply the first admin's password (their login is not created yet)
 */
public record ProvisioningStatusResponse(
        UUID tenantId,
        String status,
        String tenantStatus,
        int attempts,
        String failedStep,
        String lastError,
        String adminEmail,
        boolean needsAdminPassword,
        LocalDateTime startedAt,
        LocalDateTime completedAt,
        List<Step> steps
) {
    public record Step(String step, boolean completed, LocalDateTime completedAt) {}
}

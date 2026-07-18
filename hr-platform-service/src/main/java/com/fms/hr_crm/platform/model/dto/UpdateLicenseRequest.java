package com.fms.hr_crm.platform.model.dto;

/**
 * Overrides the per-tenant license limits. Null values leave the existing limit unchanged.
 * Limits enforce: max recruiters, max viewers, storage in MB, and resume uploads per month.
 */
public record UpdateLicenseRequest(
        Integer maxRecruiters,
        Integer maxViewers,
        Long storageLimitMb,
        Integer resumeUploadLimit
) {}
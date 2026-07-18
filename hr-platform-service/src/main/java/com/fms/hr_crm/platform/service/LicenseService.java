package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.mapper.TenantMapper;
import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.model.dto.UpdateLicenseRequest;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Manages per-tenant license limits (recruiters, viewers, storage, resume uploads).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LicenseService {

    private final TenantRepository         tenantRepository;
    private final TenantHelper             tenantHelper;
    private final TenantMapper             tenantMapper;
    private final ApplicationEventPublisher publisher;

    /**
     * Updates the per-tenant license limits. Null fields are left unchanged.
     */
    @Transactional
    public TenantResponse updateLicense(UUID tenantId, UpdateLicenseRequest request, String actor) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        if (request.maxRecruiters()     != null) tenant.setMaxRecruiters(request.maxRecruiters());
        if (request.maxViewers()        != null) tenant.setMaxViewers(request.maxViewers());
        if (request.storageLimitMb()    != null) tenant.setStorageLimitMb(request.storageLimitMb());
        if (request.resumeUploadLimit() != null) tenant.setResumeUploadLimit(request.resumeUploadLimit());
        tenantRepository.save(tenant);
        log.info("Tenant {} license limits updated", tenantId);
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor,
                AuditAction.LICENSE_UPDATED,
                "maxRecruiters=" + request.maxRecruiters() +
                ", maxViewers=" + request.maxViewers() +
                ", storageMb=" + request.storageLimitMb() +
                ", resumeLimit=" + request.resumeUploadLimit()));
        return tenantMapper.toResponse(tenant);
    }

    /**
     * Validates that a tenant has not exceeded its recruiter quota.
     * Call this before creating a new recruiter user in a tenant.
     *
     * @param tenantId     the tenant to check
     * @param currentCount the current number of active recruiters for this tenant
     */
    public void validateRecruiterLimit(UUID tenantId, int currentCount) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        if (tenant.getMaxRecruiters() != null && currentCount >= tenant.getMaxRecruiters()) {
            throw new IllegalStateException(
                    "Recruiter limit reached (" + tenant.getMaxRecruiters() + "). " +
                    "Upgrade the license or remove existing recruiters.");
        }
    }

    /**
     * Validates that a tenant has not exceeded its viewer quota.
     *
     * @param tenantId     the tenant to check
     * @param currentCount the current number of active viewers for this tenant
     */
    public void validateViewerLimit(UUID tenantId, int currentCount) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        if (tenant.getMaxViewers() != null && currentCount >= tenant.getMaxViewers()) {
            throw new IllegalStateException(
                    "Viewer limit reached (" + tenant.getMaxViewers() + "). " +
                    "Upgrade the license or remove existing viewers.");
        }
    }
}

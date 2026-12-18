package com.fms.hr_crm.platform.mapper;

import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import org.springframework.stereotype.Component;

/**
 * Converts between {@link Tenant} entities and DTOs.
 * Use this instead of {@code TenantResponse.from()} throughout the service layer.
 */
@Component
public class TenantMapper {

    public TenantResponse toResponse(Tenant tenant) {
        return new TenantResponse(
                tenant.getId(),
                tenant.getName(),
                tenant.getPlan(),
                tenant.getStatus().name(),
                tenant.getAdminEmail(),
                tenant.getUserCount(),
                tenant.getMaxRecruiters(),
                tenant.getMaxViewers(),
                tenant.getStorageLimitMb(),
                tenant.getResumeUploadLimit(),
                tenant.getSubscriptionExpiresAt(),
                tenant.getCreatedAt(),
                tenant.getSuspendedAt()
        );
    }

    /** Maps a creation request to a new entity. Does NOT persist — caller must save. */
    public Tenant toTenant(CreateTenantRequest request) {
        var tenant = new Tenant();
        tenant.setName(request.name());
        tenant.setPlan(request.plan().trim().toUpperCase(java.util.Locale.ROOT));
        tenant.setStatus(TenantStatus.TRIAL);
        tenant.setAdminEmail(request.adminEmail());
        return tenant;
    }
}

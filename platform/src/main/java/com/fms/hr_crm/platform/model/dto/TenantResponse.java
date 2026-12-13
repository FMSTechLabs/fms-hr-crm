package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.model.entity.Tenant;

import java.time.LocalDateTime;
import java.util.UUID;

public record TenantResponse(
        UUID id,
        String name,
        String plan,
        String status,
        String adminEmail,
        int userCount,
        Integer maxRecruiters,
        Integer maxViewers,
        Long storageLimitMb,
        Integer resumeUploadLimit,
        LocalDateTime subscriptionExpiresAt,
        LocalDateTime createdAt,
        LocalDateTime suspendedAt
) {
    public static TenantResponse from(Tenant t) {
        return new TenantResponse(
                t.getId(),
                t.getName(),
                t.getPlan().name(),
                t.getStatus().name(),
                t.getAdminEmail(),
                t.getUserCount(),
                t.getMaxRecruiters(),
                t.getMaxViewers(),
                t.getStorageLimitMb(),
                t.getResumeUploadLimit(),
                t.getSubscriptionExpiresAt(),
                t.getCreatedAt(),
                t.getSuspendedAt()
        );
    }
}

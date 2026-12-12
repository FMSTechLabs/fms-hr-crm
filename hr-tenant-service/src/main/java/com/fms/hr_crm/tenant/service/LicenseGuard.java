package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.client.platform.PlatformServiceClient;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Enforces the licence limits set by platform staff (max recruiters / max viewers)
 * before a tenant admin adds another agent or viewer. Agents count as recruiters.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LicenseGuard {

    private final PlatformServiceClient platformServiceClient;
    private final TenantUserRepository  userRepository;

    /**
     * Throws {@link IllegalStateException} when adding one more user with {@code role} would exceed the licence.
     * Admins are not limited.
     */
    public void assertCanAdd(UUID tenantId, TenantUserRole role) {
        if (role != TenantUserRole.AGENT && role != TenantUserRole.VIEWER) {
            return;
        }
        var license = platformServiceClient.getTenantLicense(tenantId);
        long current = userRepository.countByTenantIdAndRole(tenantId, role);
        boolean reached = role == TenantUserRole.AGENT
                ? license.recruiterLimitReached(current)
                : license.viewerLimitReached(current);
        if (reached) {
            var limit = role == TenantUserRole.AGENT ? license.maxRecruiters() : license.maxViewers();
            log.info("Licence limit reached for tenant {}: {} {} of {}", tenantId, current, role, limit);
            throw new IllegalStateException("Licence limit reached: your plan allows " + limit + " "
                    + (role == TenantUserRole.AGENT ? "agents" : "viewers")
                    + ". Ask the platform team to raise the limit.");
        }
    }
}

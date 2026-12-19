package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Enforces the licence limits set by platform staff (max recruiters / max viewers)
 * before a tenant admin adds another agent or viewer. Agents count as recruiters.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LicenseGuard {

    private final TenantDirectoryApi tenantDirectoryApi;
    private final TenantUserRepository  userRepository;
    private final com.fms.hr_crm.tenant.billing.PlanGuard planGuard;

    /**
     * Throws {@link IllegalStateException} when adding one more user with {@code role} would exceed the licence.
     * Managers and agents use recruiter seats, finance users and viewers use viewer seats; owners and admins are
     * not limited.
     */
    public void assertCanAdd(UUID tenantId, TenantUserRole role) {
        planGuard.assertCanAddUser(tenantId);
        assertSeat(tenantId, role);
    }

    private void assertSeat(UUID tenantId, TenantUserRole role) {
        if (role == null || role.managesOrganisation()) {
            return;
        }
        boolean recruiterSeat = RECRUITER_SEATS.contains(role);
        var seatRoles = recruiterSeat ? RECRUITER_SEATS : VIEWER_SEATS;
        var license = tenantDirectoryApi.getTenantLicense(tenantId);
        long current = userRepository.countByTenantIdAndRoleInAndStatusNot(tenantId, seatRoles, UserStatus.DELETED);
        boolean reached = recruiterSeat ? license.recruiterLimitReached(current) : license.viewerLimitReached(current);
        if (reached) {
            var limit = recruiterSeat ? license.maxRecruiters() : license.maxViewers();
            log.info("Licence limit reached for tenant {}: {} {} of {}", tenantId, current, seatRoles, limit);
            throw new IllegalStateException("Licence limit reached: your plan allows " + limit + " "
                    + (recruiterSeat ? "sales users (managers and agents)" : "viewers and finance users")
                    + ". Ask the platform team to raise the limit.");
        }
    }

    /** Roles that use a recruiter seat. */
    public static final Set<TenantUserRole> RECRUITER_SEATS = EnumSet.of(TenantUserRole.MANAGER, TenantUserRole.AGENT);
    /** Roles that use a viewer seat. */
    public static final Set<TenantUserRole> VIEWER_SEATS = EnumSet.of(TenantUserRole.FINANCE, TenantUserRole.VIEWER);

    /** Whether changing a user from one role to another needs a free seat. */
    public void assertCanChange(UUID tenantId, TenantUserRole from, TenantUserRole to) {
        if (to != null && to != from && !(RECRUITER_SEATS.contains(from) && RECRUITER_SEATS.contains(to))
                && !(VIEWER_SEATS.contains(from) && VIEWER_SEATS.contains(to))) {
            assertSeat(tenantId, to);
        }
    }
}

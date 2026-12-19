package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.api.platform.TenantLicenseResponse;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LicenseGuardTest {

    private final TenantDirectoryApi platform = mock(TenantDirectoryApi.class);
    private final TenantUserRepository users = mock(TenantUserRepository.class);
    private final LicenseGuard guard = new LicenseGuard(platform, users, org.mockito.Mockito.mock(com.fms.hr_crm.tenant.billing.PlanGuard.class));
    private final UUID tenant = UUID.randomUUID();

    @Test
    void refusesAgentWhenRecruiterLimitReached() {
        when(platform.getTenantLicense(tenant)).thenReturn(new TenantLicenseResponse(tenant, 2, null));
        when(users.countByTenantIdAndRoleInAndStatusNot(tenant, LicenseGuard.RECRUITER_SEATS, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(2L);
        assertThatThrownBy(() -> guard.assertCanAdd(tenant, TenantUserRole.AGENT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("2 sales users");
    }

    @Test
    void refusesViewerWhenViewerLimitReached() {
        when(platform.getTenantLicense(tenant)).thenReturn(new TenantLicenseResponse(tenant, null, 1));
        when(users.countByTenantIdAndRoleInAndStatusNot(tenant, LicenseGuard.VIEWER_SEATS, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(1L);
        assertThatThrownBy(() -> guard.assertCanAdd(tenant, TenantUserRole.VIEWER))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void allowsWhenUnderLimitOrUnlimited() {
        when(platform.getTenantLicense(tenant)).thenReturn(new TenantLicenseResponse(tenant, 3, null));
        when(users.countByTenantIdAndRoleInAndStatusNot(tenant, LicenseGuard.RECRUITER_SEATS, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(2L);
        when(users.countByTenantIdAndRoleInAndStatusNot(tenant, LicenseGuard.VIEWER_SEATS, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(50L);
        assertThatCode(() -> guard.assertCanAdd(tenant, TenantUserRole.AGENT)).doesNotThrowAnyException();
        assertThatCode(() -> guard.assertCanAdd(tenant, TenantUserRole.VIEWER)).doesNotThrowAnyException();
    }

    @Test
    void managersShareRecruiterSeatsAndMovesWithinAGroupNeedNoSeat() {
        when(platform.getTenantLicense(tenant)).thenReturn(new TenantLicenseResponse(tenant, 2, 1));
        when(users.countByTenantIdAndRoleInAndStatusNot(tenant, LicenseGuard.RECRUITER_SEATS, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(2L);
        assertThatThrownBy(() -> guard.assertCanAdd(tenant, TenantUserRole.MANAGER)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> guard.assertCanChange(tenant, TenantUserRole.VIEWER, TenantUserRole.AGENT))
                .isInstanceOf(IllegalStateException.class);
        assertThatCode(() -> guard.assertCanChange(tenant, TenantUserRole.AGENT, TenantUserRole.MANAGER)).doesNotThrowAnyException();
        assertThatCode(() -> guard.assertCanChange(tenant, TenantUserRole.AGENT, TenantUserRole.ADMIN)).doesNotThrowAnyException();
    }

    @Test
    void adminsAreNotLimitedAndPlatformIsNotCalled() {
        guard.assertCanAdd(tenant, TenantUserRole.OWNER);
        guard.assertCanAdd(tenant, TenantUserRole.ADMIN);
        verify(platform, never()).getTenantLicense(any());
    }
}

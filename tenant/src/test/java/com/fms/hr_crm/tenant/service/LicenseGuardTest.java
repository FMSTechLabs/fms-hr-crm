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
    private final LicenseGuard guard = new LicenseGuard(platform, users);
    private final UUID tenant = UUID.randomUUID();

    @Test
    void refusesAgentWhenRecruiterLimitReached() {
        when(platform.getTenantLicense(tenant)).thenReturn(new TenantLicenseResponse(tenant, 2, null));
        when(users.countByTenantIdAndRoleAndStatusNot(tenant, TenantUserRole.AGENT, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(2L);
        assertThatThrownBy(() -> guard.assertCanAdd(tenant, TenantUserRole.AGENT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("2 agents");
    }

    @Test
    void refusesViewerWhenViewerLimitReached() {
        when(platform.getTenantLicense(tenant)).thenReturn(new TenantLicenseResponse(tenant, null, 1));
        when(users.countByTenantIdAndRoleAndStatusNot(tenant, TenantUserRole.VIEWER, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(1L);
        assertThatThrownBy(() -> guard.assertCanAdd(tenant, TenantUserRole.VIEWER))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void allowsWhenUnderLimitOrUnlimited() {
        when(platform.getTenantLicense(tenant)).thenReturn(new TenantLicenseResponse(tenant, 3, null));
        when(users.countByTenantIdAndRoleAndStatusNot(tenant, TenantUserRole.AGENT, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(2L);
        when(users.countByTenantIdAndRoleAndStatusNot(tenant, TenantUserRole.VIEWER, com.fms.hr_crm.tenant.model.enums.UserStatus.DELETED)).thenReturn(50L);
        assertThatCode(() -> guard.assertCanAdd(tenant, TenantUserRole.AGENT)).doesNotThrowAnyException();
        assertThatCode(() -> guard.assertCanAdd(tenant, TenantUserRole.VIEWER)).doesNotThrowAnyException();
    }

    @Test
    void adminsAreNotLimitedAndPlatformIsNotCalled() {
        guard.assertCanAdd(tenant, TenantUserRole.ADMIN);
        verify(platform, never()).getTenantLicense(any());
    }
}

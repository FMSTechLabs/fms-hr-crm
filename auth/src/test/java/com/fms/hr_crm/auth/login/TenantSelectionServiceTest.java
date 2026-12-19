package com.fms.hr_crm.auth.login;

import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.service.MembershipService;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.api.platform.TenantStatusResponse;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.DisabledException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class TenantSelectionServiceTest {

    private final MembershipService memberships = mock(MembershipService.class);
    private final TenantDirectoryApi directory = mock(TenantDirectoryApi.class);
    private final TenantSelectionService service = new TenantSelectionService(memberships, directory);
    private final UUID home = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    private User user() {
        var user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("a@x.local");
        user.setUserType(UserType.TENANT);
        user.setTenantId(home);
        user.setRole(UserRole.TENANT_ADMIN);
        return user;
    }

    private TenantMembership membership(User user, UUID tenantId, UserRole role) {
        var m = new TenantMembership();
        m.setUserId(user.getId());
        m.setTenantId(tenantId);
        m.setRole(role);
        m.setStatus(MembershipStatus.ACTIVE);
        return m;
    }

    private void tenant(UUID id, String status, String name) {
        when(directory.getTenantStatus(id)).thenReturn(new TenantStatusResponse(id, status, name));
    }

    @Test
    void signInOpensTheCurrentOrganisationWhenItWorks() {
        var user = user();
        var current = membership(user, home, UserRole.TENANT_ADMIN);
        tenant(home, "ACTIVE", "Home");
        when(memberships.ensureForUser(user)).thenReturn(Optional.of(current));
        assertThat(service.chooseForSignIn(user)).contains(current);
        verify(memberships, never()).makeCurrent(any(), any());
    }

    @Test
    void signInFallsBackToAnotherOrganisationWhenTheCurrentOneIsBlocked() {
        var user = user();
        var elsewhere = membership(user, other, UserRole.SALES_AGENT);
        tenant(home, "SUSPENDED", "Home");
        tenant(other, "ACTIVE", "Other");
        when(memberships.active(user.getId())).thenReturn(List.of(membership(user, home, UserRole.TENANT_ADMIN), elsewhere));

        assertThat(service.chooseForSignIn(user)).contains(elsewhere);
        verify(memberships).makeCurrent(user, elsewhere);
    }

    @Test
    void signInIsRefusedWhenNoOrganisationWorks() {
        var user = user();
        tenant(home, "INACTIVE", "Home");
        when(memberships.active(user.getId())).thenReturn(List.of());
        assertThatThrownBy(() -> service.chooseForSignIn(user)).isInstanceOf(DisabledException.class)
                .hasMessageContaining("inactive");

        tenant(home, "ACTIVE", "Home");
        var suspended = membership(user, home, UserRole.TENANT_ADMIN);
        suspended.setStatus(MembershipStatus.SUSPENDED);
        when(memberships.ensureForUser(user)).thenReturn(Optional.of(suspended));
        assertThatThrownBy(() -> service.chooseForSignIn(user)).hasMessageContaining("suspended");
    }

    @Test
    void platformStaffHaveNoOrganisationAndListsMarkTheCurrentOne() {
        var staff = user();
        staff.setUserType(UserType.PLATFORM);
        assertThat(service.chooseForSignIn(staff)).isEmpty();
        assertThat(service.list(staff, null)).isEmpty();

        var user = user();
        tenant(home, "ACTIVE", "Home");
        tenant(other, "TRIAL", "Other");
        when(memberships.active(user.getId())).thenReturn(List.of(membership(user, home, UserRole.TENANT_ADMIN),
                membership(user, other, UserRole.SALES_AGENT)));
        var list = service.list(user, other);
        assertThat(list).extracting("tenantName").containsExactly("Home", "Other");
        assertThat(list).extracting("current").containsExactly(false, true);
    }

    @Test
    void aFailedLookupDoesNotLockAnyoneOut() {
        when(directory.getTenantStatus(home)).thenThrow(new IllegalStateException("down"));
        service.assertTenantUsable(home, "a@x.local");
    }
}

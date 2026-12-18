package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.TenantMembershipRepository;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.DisabledException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MembershipServiceTest {

    private final SessionAccessCache accessCache = mock(SessionAccessCache.class);
    private final TenantMembershipRepository repository = mock(TenantMembershipRepository.class);
    private final MembershipService service = new MembershipService(repository, accessCache);
    private final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(repository.save(any(TenantMembership.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private User tenantUser(UserStatus status) {
        var user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("agent@a.local");
        user.setRole(UserRole.TENANT_AGENT);
        user.setUserType(UserType.TENANT);
        user.setTenantId(tenant);
        user.setStatus(status);
        return user;
    }

    @Test
    void platformUsersHaveNoMembership() {
        var owner = new User();
        owner.setUserType(UserType.PLATFORM);
        assertThat(service.ensureForUser(owner)).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    void missingMembershipIsCreatedWithTheUsersRoleAndStatus() {
        var user = tenantUser(UserStatus.ACTIVE);
        var membership = service.ensureForUser(user).orElseThrow();
        assertThat(membership.getTenantId()).isEqualTo(tenant);
        assertThat(membership.getUserId()).isEqualTo(user.getId());
        assertThat(membership.getRole()).isEqualTo(UserRole.TENANT_AGENT);
        assertThat(membership.getStatus()).isEqualTo(MembershipStatus.ACTIVE);
        assertThat(membership.getActivatedAt()).isNotNull();
    }

    @Test
    void existingMembershipIsReturnedNotDuplicated() {
        var user = tenantUser(UserStatus.ACTIVE);
        var existing = new TenantMembership();
        existing.setStatus(MembershipStatus.ACTIVE);
        when(repository.findByUserIdAndTenantId(user.getId(), tenant)).thenReturn(Optional.of(existing));
        assertThat(service.ensureForUser(user)).containsSame(existing);
        verify(repository, never()).save(any());
    }

    @Test
    void inactiveUserGetsADeactivatedMembership() {
        assertThat(service.ensureForUser(tenantUser(UserStatus.DEACTIVATED)).orElseThrow().getStatus())
                .isEqualTo(MembershipStatus.DEACTIVATED);
    }

    @Test
    void requireActiveRefusesASuspendedMembership() {
        var user = tenantUser(UserStatus.ACTIVE);
        var suspended = new TenantMembership();
        suspended.setTenantId(tenant);
        suspended.setStatus(MembershipStatus.SUSPENDED);
        when(repository.findByUserIdAndTenantId(user.getId(), tenant)).thenReturn(Optional.of(suspended));
        assertThatThrownBy(() -> service.requireActive(user)).isInstanceOf(DisabledException.class);
    }

    @Test
    void setStatusUpdatesTheMembershipAndStampsActivation() {
        var user = tenantUser(UserStatus.ACTIVE);
        var invited = new TenantMembership();
        invited.setStatus(MembershipStatus.INVITED);
        when(repository.findByUserIdAndTenantId(user.getId(), tenant)).thenReturn(Optional.of(invited));

        service.setStatus(user, MembershipStatus.ACTIVE);

        assertThat(invited.getStatus()).isEqualTo(MembershipStatus.ACTIVE);
        assertThat(invited.getActivatedAt()).isNotNull();
        verify(repository).save(invited);
        verify(accessCache).evictUser(user.getId());
    }
}

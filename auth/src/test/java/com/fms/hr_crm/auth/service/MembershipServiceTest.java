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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class MembershipServiceTest {

    private final SessionAccessCache accessCache = mock(SessionAccessCache.class);
    private final TenantMembershipRepository repository = mock(TenantMembershipRepository.class);
    private final com.fms.hr_crm.auth.repository.UserRepository users = mock(com.fms.hr_crm.auth.repository.UserRepository.class);
    private final MembershipService service = new MembershipService(repository, accessCache, users);
    private final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(repository.save(any(TenantMembership.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private User tenantUser(UserStatus status) {
        var user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("agent@a.local");
        user.setRole(UserRole.SALES_AGENT);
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
        assertThat(membership.getRole()).isEqualTo(UserRole.SALES_AGENT);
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

    private com.fms.hr_crm.auth.entity.TenantMembership membership(UUID tenantId, com.fms.hr_crm.auth.entity.MembershipStatus status) {
        var m = new com.fms.hr_crm.auth.entity.TenantMembership();
        m.setId(UUID.randomUUID());
        m.setUserId(USER_ID);
        m.setTenantId(tenantId);
        m.setRole(com.fms.hr_crm.common.model.UserRole.SALES_AGENT);
        m.setStatus(status);
        return m;
    }

    private static final UUID USER_ID = UUID.randomUUID();

    @Test
    void listsActiveMembershipsAndSeesOtherOrganisations() {
        var here = membership(tenant, com.fms.hr_crm.auth.entity.MembershipStatus.ACTIVE);
        var elsewhere = membership(UUID.randomUUID(), com.fms.hr_crm.auth.entity.MembershipStatus.INVITED);
        var gone = membership(UUID.randomUUID(), com.fms.hr_crm.auth.entity.MembershipStatus.DEACTIVATED);
        when(repository.findAllByUserId(USER_ID)).thenReturn(java.util.List.of(here, elsewhere, gone));

        org.assertj.core.api.Assertions.assertThat(service.active(USER_ID)).containsExactly(here);
        org.assertj.core.api.Assertions.assertThat(service.hasOtherMemberships(USER_ID, tenant)).isTrue();
        when(repository.findAllByUserId(USER_ID)).thenReturn(java.util.List.of(here, gone));
        org.assertj.core.api.Assertions.assertThat(service.hasOtherMemberships(USER_ID, tenant)).isFalse();
    }

    @Test
    void requireActiveByIdRefusesAnEndedMembership() {
        var ended = membership(tenant, com.fms.hr_crm.auth.entity.MembershipStatus.SUSPENDED);
        when(repository.findById(ended.getId())).thenReturn(java.util.Optional.of(ended));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.requireActive(ended.getId()))
                .isInstanceOf(org.springframework.security.authentication.DisabledException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.requireActive(UUID.randomUUID()))
                .isInstanceOf(org.springframework.security.authentication.DisabledException.class);
    }

    @Test
    void makeCurrentPointsTheAccountAtTheMembership() {
        var user = new User();
        user.setEmail("a@x.local");
        user.setTenantId(UUID.randomUUID());
        user.setRole(com.fms.hr_crm.common.model.UserRole.TENANT_ADMIN);
        var other = membership(tenant, com.fms.hr_crm.auth.entity.MembershipStatus.ACTIVE);

        service.makeCurrent(user, other);

        org.assertj.core.api.Assertions.assertThat(user.getTenantId()).isEqualTo(tenant);
        org.assertj.core.api.Assertions.assertThat(user.getRole()).isEqualTo(com.fms.hr_crm.common.model.UserRole.SALES_AGENT);
        verify(users).save(user);
    }

    @Test
    void inviteCreatesAWaitingMembershipUnlessTheyAreAlreadyAMember() {
        var user = new User();
        user.setEmail("a@x.local");
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var invited = service.invite(user, tenant, com.fms.hr_crm.common.model.UserRole.TENANT_VIEWER);
        org.assertj.core.api.Assertions.assertThat(invited.getStatus()).isEqualTo(com.fms.hr_crm.auth.entity.MembershipStatus.INVITED);

        var member = membership(tenant, com.fms.hr_crm.auth.entity.MembershipStatus.ACTIVE);
        when(repository.findByUserIdAndTenantId(any(), eq(tenant))).thenReturn(java.util.Optional.of(member));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.invite(user, tenant,
                com.fms.hr_crm.common.model.UserRole.TENANT_VIEWER)).isInstanceOf(IllegalStateException.class);

        member.setStatus(com.fms.hr_crm.auth.entity.MembershipStatus.DEACTIVATED);
        org.assertj.core.api.Assertions.assertThat(service.invite(user, tenant,
                com.fms.hr_crm.common.model.UserRole.SALES_MANAGER).getRole()).isEqualTo(com.fms.hr_crm.common.model.UserRole.SALES_MANAGER);
    }
}

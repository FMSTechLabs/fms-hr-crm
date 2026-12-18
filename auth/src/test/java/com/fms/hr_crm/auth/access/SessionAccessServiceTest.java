package com.fms.hr_crm.auth.access;

import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserSession;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.repository.TenantMembershipRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.SessionService;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.api.platform.TenantStatusResponse;
import com.fms.hr_crm.common.event.TenantStatusChangedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SessionAccessServiceTest {

    private final SessionService sessionService = mock(SessionService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TenantMembershipRepository membershipRepository = mock(TenantMembershipRepository.class);
    private final TenantDirectoryApi tenantDirectory = mock(TenantDirectoryApi.class);
    private final SessionAccessCache cache = new SessionAccessCache(60);
    private final SessionAccessService service =
            new SessionAccessService(sessionService, userRepository, membershipRepository, tenantDirectory, cache);

    private final UUID tenantId = UUID.randomUUID();
    private User user;
    private UserSession session;
    private TenantMembership membership;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("agent@a.local");
        user.setTenantId(tenantId);
        user.setStatus(UserStatus.ACTIVE);
        membership = new TenantMembership();
        membership.setId(UUID.randomUUID());
        membership.setStatus(MembershipStatus.ACTIVE);
        membership.setTenantId(tenantId);
        session = new UserSession();
        session.setId(UUID.randomUUID());
        session.setUserId(user.getId());
        session.setMembershipId(membership.getId());

        when(sessionService.findActive(session.getId())).thenReturn(Optional.of(session));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(membershipRepository.findById(membership.getId())).thenReturn(Optional.of(membership));
        tenantIs("ACTIVE");
    }

    private void tenantIs(String status) {
        when(tenantDirectory.getTenantStatus(tenantId)).thenReturn(new TenantStatusResponse(tenantId, status));
    }

    @Test
    void liveSessionOfAnActiveUserInAnActiveTenantIsAllowed() {
        assertThat(service.isAccessAllowed(session.getId())).isTrue();
    }

    @Test
    void trialTenantsAreAllowed() {
        tenantIs("TRIAL");
        assertThat(service.isAccessAllowed(session.getId())).isTrue();
    }

    @Test
    void endedOrUnknownSessionIsRefused() {
        assertThat(service.isAccessAllowed(UUID.randomUUID())).isFalse();
    }

    @Test
    void suspendedUserIsRefused() {
        user.setStatus(UserStatus.SUSPENDED);
        assertThat(service.isAccessAllowed(session.getId())).isFalse();
    }

    @Test
    void suspendedMembershipIsRefused() {
        membership.setStatus(MembershipStatus.SUSPENDED);
        assertThat(service.isAccessAllowed(session.getId())).isFalse();
    }

    @Test
    void suspendedTenantIsRefused() {
        tenantIs("SUSPENDED");
        assertThat(service.isAccessAllowed(session.getId())).isFalse();
    }

    @Test
    void tenantThatCannotBeCheckedIsRefused() {
        when(tenantDirectory.getTenantStatus(tenantId)).thenThrow(new IllegalStateException("gone"));
        assertThat(service.isAccessAllowed(session.getId())).isFalse();
    }

    @Test
    void platformUserNeedsNoMembershipOrTenant() {
        user.setTenantId(null);
        session.setMembershipId(null);
        assertThat(service.isAccessAllowed(session.getId())).isTrue();
        verifyNoInteractions(tenantDirectory);
    }

    @Test
    void decisionIsCachedUntilAnEvictionArrives() {
        assertThat(service.isAccessAllowed(session.getId())).isTrue();
        tenantIs("SUSPENDED");
        assertThat(service.isAccessAllowed(session.getId())).isTrue();
        verify(sessionService, times(1)).findActive(session.getId());

        service.onTenantStatusChanged(new TenantStatusChangedEvent(tenantId, "SUSPENDED"));

        assertThat(service.isAccessAllowed(session.getId())).isFalse();
    }

    @Test
    void theSessionsOwnOrganisationCountsNotTheOneTheAccountPointsTo() {
        user.setTenantId(UUID.randomUUID());     // switched elsewhere in another tab
        tenantIs("SUSPENDED");
        assertThat(service.isAccessAllowed(session.getId())).isFalse();
    }
}

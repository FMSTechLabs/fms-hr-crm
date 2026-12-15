package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.RefreshToken;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.RefreshTokenRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Status changes from other modules (D1: a deleted tenant user must lose their login) and refresh checks. */
class AuthServiceUserStatusTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final MembershipService membershipService = mock(MembershipService.class);
    private final SessionService sessionService = mock(SessionService.class);
    private AuthService authService;

    private final UUID tenantA = UUID.randomUUID();
    private final UUID tenantB = UUID.randomUUID();

    private final SessionAccessCache accessCache = mock(SessionAccessCache.class);

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, refreshTokenRepository, mock(JwtService.class),
                mock(PasswordEncoder.class), mock(TenantDirectoryApi.class), mock(ApplicationEventPublisher.class), membershipService, sessionService, accessCache, 7, true);
    }

    private User user(String email, UserRole role, UserType type, UUID tenantId) {
        var user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setRole(role);
        user.setUserType(type);
        user.setTenantId(tenantId);
        user.setStatus(UserStatus.ACTIVE);
        when(userRepository.findByNormalizedEmail(email)).thenReturn(Optional.of(user));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void tenantAdminDeactivatesAUserInOwnTenantAndTheirSessionsAreRevoked() {
        user("admin@a.local", UserRole.TENANT_ADMIN, UserType.TENANT, tenantA);
        var agent = user("agent@a.local", UserRole.TENANT_AGENT, UserType.TENANT, tenantA);

        authService.setUserStatus(agent.getId(), UserStatus.INACTIVE, "admin@a.local");

        assertThat(agent.getStatus()).isEqualTo(UserStatus.INACTIVE);
        verify(userRepository).save(agent);
        verify(sessionService).revokeAll(agent.getId(), SessionRevokeReason.ACCOUNT_DISABLED);
        verify(membershipService).setStatus(agent, MembershipStatus.DEACTIVATED);
        verify(accessCache).evictUser(agent.getId());
    }

    @Test
    void reactivatingDoesNotRevokeSessions() {
        user("owner@x.local", UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null);
        var agent = user("agent@a.local", UserRole.TENANT_AGENT, UserType.TENANT, tenantA);
        agent.setStatus(UserStatus.SUSPENDED);

        authService.setUserStatus(agent.getId(), UserStatus.ACTIVE, "owner@x.local");

        assertThat(agent.getStatus()).isEqualTo(UserStatus.ACTIVE);
        verify(sessionService, never()).revokeAll(any(), any());
        verify(accessCache).evictUser(agent.getId());
    }

    @Test
    void tenantAdminMayNotChangeAUserOfAnotherTenant() {
        user("admin@a.local", UserRole.TENANT_ADMIN, UserType.TENANT, tenantA);
        var other = user("agent@b.local", UserRole.TENANT_AGENT, UserType.TENANT, tenantB);

        assertThatThrownBy(() -> authService.setUserStatus(other.getId(), UserStatus.INACTIVE, "admin@a.local"))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(other.getStatus()).isEqualTo(UserStatus.ACTIVE);
        verify(sessionService, never()).revokeAll(any(), any());
    }

    @Test
    void tenantAdminMayNotChangeAPlatformUser() {
        user("admin@a.local", UserRole.TENANT_ADMIN, UserType.TENANT, tenantA);
        var owner = user("owner@x.local", UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null);

        assertThatThrownBy(() -> authService.setUserStatus(owner.getId(), UserStatus.SUSPENDED, "admin@a.local"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void agentMayNotChangeStatuses() {
        user("agent@a.local", UserRole.TENANT_AGENT, UserType.TENANT, tenantA);
        var viewer = user("viewer@a.local", UserRole.TENANT_VIEWER, UserType.TENANT, tenantA);

        assertThatThrownBy(() -> authService.setUserStatus(viewer.getId(), UserStatus.INACTIVE, "agent@a.local"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void nobodyMayDeactivateThemselves() {
        var admin = user("admin@a.local", UserRole.TENANT_ADMIN, UserType.TENANT, tenantA);

        assertThatThrownBy(() -> authService.setUserStatus(admin.getId(), UserStatus.INACTIVE, "admin@a.local"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void refreshIsRefusedForAnInactiveUserAndTheTokenStaysRevoked() {
        var agent = user("agent@a.local", UserRole.TENANT_AGENT, UserType.TENANT, tenantA);
        agent.setStatus(UserStatus.INACTIVE);
        var token = new RefreshToken();
        token.setToken("rt");
        token.setUserId(agent.getId());
        token.setExpiresAt(LocalDateTime.now().plusDays(1));
        when(refreshTokenRepository.findByTokenAndRevokedFalse("rt")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> authService.refresh("rt")).isInstanceOf(DisabledException.class);
        assertThat(token.isRevoked()).isTrue();
    }
}

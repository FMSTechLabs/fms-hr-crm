package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.RefreshToken;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
    private final com.fms.hr_crm.auth.login.RefreshTokenService refreshTokens = mock(com.fms.hr_crm.auth.login.RefreshTokenService.class);
    private final MembershipService membershipService = mock(MembershipService.class);
    private final SessionService sessionService = mock(SessionService.class);
    private AuthService authService;

    private final UUID tenantA = UUID.randomUUID();
    private final UUID tenantB = UUID.randomUUID();

    private final SessionAccessCache accessCache = mock(SessionAccessCache.class);

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, refreshTokens, mock(com.fms.hr_crm.auth.login.LoginAttemptService.class), mock(JwtService.class),
                mock(PasswordEncoder.class), new UserAdministrationPolicy(userRepository, mock(com.fms.hr_crm.auth.repository.TenantMembershipRepository.class)), membershipService, sessionService, accessCache, mock(com.fms.hr_crm.auth.login.TenantSelectionService.class), true);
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
        var agent = user("agent@a.local", UserRole.SALES_AGENT, UserType.TENANT, tenantA);

        authService.setUserStatus(agent.getId(), UserStatus.DEACTIVATED, "admin@a.local");

        assertThat(agent.getStatus()).isEqualTo(UserStatus.DEACTIVATED);
        verify(userRepository).save(agent);
        verify(sessionService).revokeAll(agent.getId(), SessionRevokeReason.ACCOUNT_DISABLED);
        verify(membershipService).setStatus(agent, MembershipStatus.DEACTIVATED);
        verify(accessCache).evictUser(agent.getId());
    }

    @Test
    void reactivatingDoesNotRevokeSessions() {
        user("owner@x.local", UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null);
        var agent = user("agent@a.local", UserRole.SALES_AGENT, UserType.TENANT, tenantA);
        agent.setStatus(UserStatus.SUSPENDED);

        authService.setUserStatus(agent.getId(), UserStatus.ACTIVE, "owner@x.local");

        assertThat(agent.getStatus()).isEqualTo(UserStatus.ACTIVE);
        verify(sessionService, never()).revokeAll(any(), any());
        verify(accessCache).evictUser(agent.getId());
    }

    @Test
    void tenantAdminMayNotChangeAUserOfAnotherTenant() {
        user("admin@a.local", UserRole.TENANT_ADMIN, UserType.TENANT, tenantA);
        var other = user("agent@b.local", UserRole.SALES_AGENT, UserType.TENANT, tenantB);

        assertThatThrownBy(() -> authService.setUserStatus(other.getId(), UserStatus.DEACTIVATED, "admin@a.local"))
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
        user("agent@a.local", UserRole.SALES_AGENT, UserType.TENANT, tenantA);
        var viewer = user("viewer@a.local", UserRole.TENANT_VIEWER, UserType.TENANT, tenantA);

        assertThatThrownBy(() -> authService.setUserStatus(viewer.getId(), UserStatus.DEACTIVATED, "agent@a.local"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void nobodyMayDeactivateThemselves() {
        var admin = user("admin@a.local", UserRole.TENANT_ADMIN, UserType.TENANT, tenantA);

        assertThatThrownBy(() -> authService.setUserStatus(admin.getId(), UserStatus.DEACTIVATED, "admin@a.local"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void refreshIsRefusedForAnInactiveUserAndNoNewTokenIsIssued() {
        var agent = user("agent@a.local", UserRole.SALES_AGENT, UserType.TENANT, tenantA);
        agent.setStatus(UserStatus.DEACTIVATED);
        var token = new RefreshToken();
        token.setUserId(agent.getId());
        token.setExpiresAt(LocalDateTime.now().plusDays(1));
        when(refreshTokens.consume("rt")).thenReturn(token);

        assertThatThrownBy(() -> authService.refresh("rt")).isInstanceOf(DisabledException.class);
        verify(refreshTokens, never()).issue(any(), any());
    }

    @Test
    void deleteAnonymisesTheLoginAndEndsEverySession() {
        user("admin@a.local", UserRole.TENANT_ADMIN, UserType.TENANT, tenantA);
        var agent = user("agent@a.local", UserRole.SALES_AGENT, UserType.TENANT, tenantA);

        authService.deleteUser(agent.getId(), "admin@a.local");

        assertThat(agent.getStatus()).isEqualTo(UserStatus.DELETED);
        assertThat(agent.getEmail()).isEqualTo("deleted-" + agent.getId() + "@deleted.invalid");
        assertThat(agent.getDeletedAt()).isNotNull();
        verify(membershipService).setStatus(agent, MembershipStatus.DEACTIVATED);
        verify(sessionService).revokeAll(agent.getId(), SessionRevokeReason.ACCOUNT_DISABLED);

        when(userRepository.findByNormalizedEmail(agent.getEmail())).thenReturn(Optional.of(agent));
        authService.deleteUser(agent.getId(), "admin@a.local");     // already deleted: nothing more happens
        verify(sessionService, times(1)).revokeAll(any(), any());
        assertThatThrownBy(() -> authService.setUserStatus(agent.getId(), UserStatus.ACTIVE, "admin@a.local"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> authService.unlockUser(agent.getEmail()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void deleteIsRefusedOutsideTheCallersTenantAndForPendingInvitations() {
        user("admin@a.local", UserRole.TENANT_ADMIN, UserType.TENANT, tenantA);
        var other = user("agent@b.local", UserRole.SALES_AGENT, UserType.TENANT, tenantB);
        assertThatThrownBy(() -> authService.deleteUser(other.getId(), "admin@a.local"))
                .isInstanceOf(AccessDeniedException.class);

        var invited = user("new@a.local", UserRole.SALES_AGENT, UserType.TENANT, tenantA);
        invited.setStatus(UserStatus.INVITED);
        assertThatThrownBy(() -> authService.deleteUser(invited.getId(), "admin@a.local"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void oldStatusNameIsReadAsDeactivated() {
        assertThat(UserStatus.parse("INACTIVE")).isEqualTo(UserStatus.DEACTIVATED);
        assertThat(UserStatus.parse("SUSPENDED")).isEqualTo(UserStatus.SUSPENDED);
    }
}

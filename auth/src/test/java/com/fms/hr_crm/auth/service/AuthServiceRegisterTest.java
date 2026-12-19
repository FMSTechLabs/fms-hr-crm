package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.dto.RegisterRequest;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthServiceRegisterTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final MembershipService membershipService = mock(MembershipService.class);
    private final SessionService sessionService = mock(SessionService.class);
    private AuthService authService;

    private final UUID tenantA = UUID.randomUUID();
    private final UUID tenantB = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, mock(com.fms.hr_crm.auth.login.RefreshTokenService.class), mock(com.fms.hr_crm.auth.login.LoginAttemptService.class), mock(JwtService.class),
                passwordEncoder, new UserAdministrationPolicy(userRepository, mock(com.fms.hr_crm.auth.repository.TenantMembershipRepository.class)), membershipService, sessionService, mock(SessionAccessCache.class), mock(com.fms.hr_crm.auth.login.TenantSelectionService.class), true);
        when(passwordEncoder.encode(any())).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
    }

    private void caller(String email, UserRole role, UUID tenantId) {
        var user = new User();
        user.setEmail(email);
        user.setRole(role);
        user.setTenantId(tenantId);
        when(userRepository.findByNormalizedEmail(email)).thenReturn(Optional.of(user));
    }

    private RegisterRequest request(UserRole role, UserType type, UUID tenantId) {
        return new RegisterRequest("new@x.local", "Password1!", "New", "User", role, type, tenantId, null);
    }

    @Test
    void platformAdminMayCreateAnyUserAndGetsTheNewId() {
        caller("owner@x.local", UserRole.PLATFORM_ADMIN, null);
        var response = authService.register(request(UserRole.TENANT_ADMIN, UserType.TENANT, tenantA), "owner@x.local");
        assertThat(response.userId()).isNotNull();
    }

    @Test
    void tenantAdminMayCreateTenantUsersInOwnTenant() {
        caller("admin@a.local", UserRole.TENANT_ADMIN, tenantA);
        var response = authService.register(request(UserRole.SALES_AGENT, UserType.TENANT, tenantA), "admin@a.local");
        assertThat(response.userId()).isNotNull();
    }

    @Test
    void tenantAdminMayNotCreateUsersInAnotherTenant() {
        caller("admin@a.local", UserRole.TENANT_ADMIN, tenantA);
        assertThatThrownBy(() -> authService.register(request(UserRole.SALES_AGENT, UserType.TENANT, tenantB), "admin@a.local"))
                .isInstanceOf(AccessDeniedException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void tenantAdminMayNotCreatePlatformUsers() {
        caller("admin@a.local", UserRole.TENANT_ADMIN, tenantA);
        assertThatThrownBy(() -> authService.register(request(UserRole.PLATFORM_ADMIN, UserType.PLATFORM, null), "admin@a.local"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void agentMayNotCreateUsers() {
        caller("agent@a.local", UserRole.SALES_AGENT, tenantA);
        assertThatThrownBy(() -> authService.register(request(UserRole.SALES_AGENT, UserType.TENANT, tenantA), "agent@a.local"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void duplicateEmailIsRejected() {
        caller("owner@x.local", UserRole.PLATFORM_ADMIN, null);
        when(userRepository.existsByNormalizedEmail("new@x.local")).thenReturn(true);
        assertThatThrownBy(() -> authService.register(request(UserRole.TENANT_ADMIN, UserType.TENANT, tenantA), "owner@x.local"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void newUserMustChangePasswordWhenForced() {
        caller("owner@x.local", UserRole.PLATFORM_ADMIN, null);
        authService.register(request(UserRole.TENANT_ADMIN, UserType.TENANT, tenantA), "owner@x.local");

        var captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().isMustChangePassword()).isTrue();
    }

    @Test
    void newUserKeepsPasswordWhenNotForced() {
        authService = new AuthService(userRepository, mock(com.fms.hr_crm.auth.login.RefreshTokenService.class), mock(com.fms.hr_crm.auth.login.LoginAttemptService.class), mock(JwtService.class),
                passwordEncoder, new UserAdministrationPolicy(userRepository, mock(com.fms.hr_crm.auth.repository.TenantMembershipRepository.class)), membershipService, sessionService, mock(SessionAccessCache.class), mock(com.fms.hr_crm.auth.login.TenantSelectionService.class), false);
        caller("owner@x.local", UserRole.PLATFORM_ADMIN, null);
        authService.register(request(UserRole.TENANT_ADMIN, UserType.TENANT, tenantA), "owner@x.local");

        var captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().isMustChangePassword()).isFalse();
    }
}

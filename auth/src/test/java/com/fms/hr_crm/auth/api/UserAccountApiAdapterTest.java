package com.fms.hr_crm.auth.api;

import com.fms.hr_crm.auth.dto.RegisterRequest;
import com.fms.hr_crm.auth.dto.RegisterResponse;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.service.AuthService;
import com.fms.hr_crm.common.api.auth.RegisterUserRequest;
import com.fms.hr_crm.common.api.auth.ResetPasswordRequest;
import com.fms.hr_crm.common.api.auth.UnlockUserRequest;
import com.fms.hr_crm.common.model.UserRole;
import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAccountApiAdapterTest {

    private final AuthService authService = mock(AuthService.class);
    private final com.fms.hr_crm.auth.repository.UserRepository userRepository =
            mock(com.fms.hr_crm.auth.repository.UserRepository.class);
    private final com.fms.hr_crm.auth.password.PasswordChangeService passwordChange =
            mock(com.fms.hr_crm.auth.password.PasswordChangeService.class);
    private final UserAccountApiAdapter adapter = new UserAccountApiAdapter(authService, mock(com.fms.hr_crm.auth.invitation.InvitationService.class), passwordChange, userRepository,
            Validation.buildDefaultValidatorFactory().getValidator());

    @Test
    void findsTheUserIdByEmail() {
        var user = new com.fms.hr_crm.auth.entity.User();
        user.setId(UUID.randomUUID());
        when(userRepository.findByEmail("a@x.local")).thenReturn(java.util.Optional.of(user));
        assertThat(adapter.findUserIdByEmail("a@x.local")).contains(user.getId());
        assertThat(adapter.findUserIdByEmail("missing@x.local")).isEmpty();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(String email) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                email, null, List.of(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"))));
    }

    private RegisterUserRequest request(String password) {
        return new RegisterUserRequest("new@x.local", password, "New", "User",
                "TENANT_ADMIN", "TENANT", UUID.randomUUID(), "Acme");
    }

    @Test
    void registersWithTheSignedInUserAsCaller() {
        signIn("owner@x.local");
        var newId = UUID.randomUUID();
        when(authService.register(any(), eq("owner@x.local"))).thenReturn(new RegisterResponse(newId));

        var response = adapter.registerUser(request("Password1!"));

        var captor = ArgumentCaptor.forClass(RegisterRequest.class);
        verify(authService).register(captor.capture(), eq("owner@x.local"));
        assertThat(captor.getValue().role()).isEqualTo(UserRole.TENANT_ADMIN);
        assertThat(captor.getValue().userType()).isEqualTo(UserType.TENANT);
        assertThat(captor.getValue().tenantName()).isEqualTo("Acme");
        assertThat(response.userId()).isEqualTo(newId);
    }

    @Test
    void rejectsInvalidRequestsLikeTheRestEndpoint() {
        signIn("owner@x.local");

        assertThatThrownBy(() -> adapter.registerUser(request("short")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("password");
        verify(authService, never()).register(any(), anyString());
    }

    @Test
    void refusesWithoutASignedInUser() {
        assertThatThrownBy(() -> adapter.registerUser(request("Password1!")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void resetsPasswordAndUnlocks() {
        adapter.adminResetPassword(new ResetPasswordRequest("u@x.local", "NewPassword1!"));
        adapter.unlockUser(new UnlockUserRequest("u@x.local"));

        verify(passwordChange).adminReset("u@x.local", "NewPassword1!");
        verify(authService).unlockUser("u@x.local");
    }
}

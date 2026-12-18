package com.fms.hr_crm.auth.password;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.SessionService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PasswordChangeServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordService passwords = mock(PasswordService.class);
    private final SessionService sessions = mock(SessionService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PasswordChangeService service = new PasswordChangeService(users, passwords, sessions,
            mock(SessionAccessCache.class), events);
    private final User user = new User();

    PasswordChangeServiceTest() {
        user.setId(UUID.randomUUID());
        user.setEmail("a@x.local");
        when(users.findByNormalizedEmail("a@x.local")).thenReturn(Optional.of(user));
    }

    @Test
    void changeChecksTheCurrentPasswordAndSignsOutEverywhere() {
        user.setMustChangePassword(true);
        when(passwords.matches(user, "Old12345x")).thenReturn(true);
        service.change("a@x.local", "Old12345x", "New12345x");
        verify(passwords).change(user, "New12345x", true);
        assertThat(user.isMustChangePassword()).isFalse();
        verify(sessions).revokeAll(user.getId(), SessionRevokeReason.PASSWORD_CHANGED);
        verify(events).publishEvent(any(AccountEmailEvent.class));
    }

    @Test
    void aWrongCurrentPasswordChangesNothing() {
        assertThatThrownBy(() -> service.change("a@x.local", "wrong", "New12345x"))
                .isInstanceOf(BadCredentialsException.class);
        verify(passwords, never()).change(any(), any(), anyBoolean());
        verifyNoInteractions(sessions);
    }

    @Test
    void adminResetForcesAChangeAtNextSignIn() {
        service.adminReset("a@x.local", "Temp12345x");
        verify(passwords).change(user, "Temp12345x", true);
        assertThat(user.isMustChangePassword()).isTrue();
        verify(sessions).revokeAll(user.getId(), SessionRevokeReason.PASSWORD_RESET);
    }
}

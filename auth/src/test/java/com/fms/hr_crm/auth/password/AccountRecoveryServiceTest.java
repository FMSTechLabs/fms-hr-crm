package com.fms.hr_crm.auth.password;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.AccountTokenPurpose;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.SessionService;
import com.fms.hr_crm.auth.token.LinkUnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AccountRecoveryServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final AccountTokenService tokens = mock(AccountTokenService.class);
    private final PasswordService passwords = mock(PasswordService.class);
    private final SessionService sessions = mock(SessionService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final AccountRecoveryService service = new AccountRecoveryService(users, tokens, passwords, sessions,
            mock(SessionAccessCache.class),
            new AccountSecurityProperties(8, 5, Duration.ofHours(1), Duration.ofHours(24), 3), events);

    private User user(UserStatus status) {
        var user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("a@x.local");
        user.setStatus(status);
        when(users.findByNormalizedEmail("a@x.local")).thenReturn(Optional.of(user));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void forgotPasswordEmailsAnActiveAccount() {
        var user = user(UserStatus.ACTIVE);
        when(tokens.mayIssue(user.getId(), AccountTokenPurpose.PASSWORD_RESET)).thenReturn(true);
        when(tokens.issue(user.getId(), AccountTokenPurpose.PASSWORD_RESET, Duration.ofHours(1)))
                .thenReturn(new AccountTokenService.Issued("tok", LocalDateTime.now().plusHours(1)));

        service.requestPasswordReset(" A@x.local ");

        var event = ArgumentCaptor.forClass(AccountEmailEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().kind()).isEqualTo(AccountEmailEvent.Kind.PASSWORD_RESET);
        assertThat(event.getValue().token()).isEqualTo("tok");
    }

    @Test
    void forgotPasswordSaysNothingForUnknownInactiveOrThrottledAccounts() {
        service.requestPasswordReset("nobody@x.local");
        service.requestPasswordReset(" ");
        var invited = user(UserStatus.INVITED);
        service.requestPasswordReset("a@x.local");
        invited.setStatus(UserStatus.ACTIVE);
        when(tokens.mayIssue(invited.getId(), AccountTokenPurpose.PASSWORD_RESET)).thenReturn(false);
        service.requestPasswordReset("a@x.local");

        verifyNoInteractions(events);
        verify(tokens, never()).issue(any(), any(), any());
    }

    @Test
    void resetSetsThePasswordAndEndsEverySession() {
        var user = user(UserStatus.ACTIVE);
        user.setMustChangePassword(true);
        when(tokens.redeem("tok", AccountTokenPurpose.PASSWORD_RESET)).thenReturn(user.getId());

        service.resetPassword("tok", "New12345x");

        verify(passwords).change(user, "New12345x", true);
        assertThat(user.isMustChangePassword()).isFalse();
        assertThat(user.isEmailVerified()).isTrue();
        verify(sessions).revokeAll(user.getId(), SessionRevokeReason.PASSWORD_RESET);
        verify(events).publishEvent(any(AccountEmailEvent.class));
    }

    @Test
    void resetIsRefusedForASuspendedAccount() {
        var user = user(UserStatus.SUSPENDED);
        when(tokens.redeem("tok", AccountTokenPurpose.PASSWORD_RESET)).thenReturn(user.getId());
        assertThatThrownBy(() -> service.resetPassword("tok", "New12345x")).isInstanceOf(LinkUnavailableException.class);
        verifyNoInteractions(passwords);
    }

    @Test
    void verificationIsSentOnceAndMarksTheAddress() {
        var user = user(UserStatus.ACTIVE);
        when(tokens.mayIssue(user.getId(), AccountTokenPurpose.EMAIL_VERIFICATION)).thenReturn(true);
        when(tokens.issue(any(), any(), any())).thenReturn(new AccountTokenService.Issued("v", LocalDateTime.now()));
        service.requestEmailVerification("a@x.local");
        verify(events).publishEvent(any(AccountEmailEvent.class));

        when(tokens.redeem("v", AccountTokenPurpose.EMAIL_VERIFICATION)).thenReturn(user.getId());
        service.verifyEmail("v");
        assertThat(user.isEmailVerified()).isTrue();
        assertThatThrownBy(() -> service.requestEmailVerification("a@x.local")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void verificationIsThrottled() {
        user(UserStatus.ACTIVE);
        when(tokens.mayIssue(any(), any())).thenReturn(false);
        assertThatThrownBy(() -> service.requestEmailVerification("a@x.local")).isInstanceOf(IllegalStateException.class);
    }
}

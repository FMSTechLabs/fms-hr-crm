package com.fms.hr_crm.auth.login;

import com.fms.hr_crm.auth.dto.ClientInfo;
import com.fms.hr_crm.auth.entity.LoginEvent;
import com.fms.hr_crm.auth.entity.LoginOutcome;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.repository.LoginEventRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.LockedException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class LoginAttemptServiceTest {

    private final LoginEventRepository events = mock(LoginEventRepository.class);
    private final LoginAttemptService service = new LoginAttemptService(events, mock(UserRepository.class),
            new LoginProtectionProperties(3, Duration.ofMinutes(15)));
    private final ClientInfo client = new ClientInfo("10.0.0.1", "JUnit");
    private final User user = new User();

    LoginAttemptServiceTest() {
        user.setId(UUID.randomUUID());
        user.setEmail("a@x.local");
    }

    @Test
    void theAccountLocksAfterTooManyWrongPasswords() {
        service.wrongPassword(user, client);
        service.wrongPassword(user, client);
        assertThatCode(() -> service.assertNotLockedOut(user, client)).doesNotThrowAnyException();
        service.wrongPassword(user, client);

        assertThat(user.getLockedUntil()).isAfter(LocalDateTime.now().plusMinutes(14));
        assertThatThrownBy(() -> service.assertNotLockedOut(user, client))
                .isInstanceOf(LockedException.class).hasMessageContaining("15 minutes");
    }

    @Test
    void aLockRunsOutAndSuccessClearsTheCount() {
        user.setLockedUntil(LocalDateTime.now().minusSeconds(1));
        assertThatCode(() -> service.assertNotLockedOut(user, client)).doesNotThrowAnyException();
        user.setFailedLoginCount(2);
        service.succeeded(user, client);
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void everyAttemptIsRecorded() {
        service.record(null, " Who@X.local ", LoginOutcome.UNKNOWN_EMAIL, new ClientInfo("1.2.3.4", "x".repeat(255)));
        var event = ArgumentCaptor.forClass(LoginEvent.class);
        verify(events).save(event.capture());
        assertThat(event.getValue().getEmail()).isEqualTo("who@x.local");
        assertThat(event.getValue().getOutcome()).isEqualTo(LoginOutcome.UNKNOWN_EMAIL);
        assertThat(event.getValue().getIpAddress()).isEqualTo("1.2.3.4");
    }

    @Test
    void historyAndClearingTheLock() {
        when(events.findTop20ByUserIdOrderByCreatedAtDesc(user.getId())).thenReturn(List.of(new LoginEvent()));
        assertThat(service.history(user.getId())).hasSize(1);
        user.setLockedUntil(LocalDateTime.now().plusHours(1));
        service.clearLockout(user);
        assertThat(user.getLockedUntil()).isNull();
    }
}

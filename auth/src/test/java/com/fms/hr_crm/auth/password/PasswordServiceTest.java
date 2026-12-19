package com.fms.hr_crm.auth.password;

import com.fms.hr_crm.auth.entity.PasswordHistoryEntry;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.repository.PasswordHistoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PasswordServiceTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final PasswordHistoryRepository history = mock(PasswordHistoryRepository.class);
    private final AccountSecurityProperties properties =
            new AccountSecurityProperties(8, 5, Duration.ofHours(1), Duration.ofHours(24), 3);
    private final PasswordService service =
            new PasswordService(new PasswordPolicy(properties), encoder, history, properties);

    private User user(String password) {
        var user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("a@x.local");
        user.setPassword(encoder.encode(password));
        return user;
    }

    @Test
    void changeStoresTheNewHashAndRemembersTheOldOne() {
        var user = user("Old12345x");
        var oldHash = user.getPassword();
        service.change(user, "New12345x", true);

        assertThat(service.matches(user, "New12345x")).isTrue();
        assertThat(user.getPasswordChangedAt()).isNotNull();
        verify(history).save(argThat((PasswordHistoryEntry e) -> e.getPasswordHash().equals(oldHash)));
    }

    @Test
    void theCurrentAndRecentPasswordsCannotBeReused() {
        var user = user("Old12345x");
        assertThatThrownBy(() -> service.change(user, "Old12345x", true)).hasMessageContaining("not used recently");

        var earlier = new PasswordHistoryEntry();
        earlier.setPasswordHash(encoder.encode("Older1234x"));
        when(history.findByUserIdOrderByCreatedAtDesc(eq(user.getId()), any())).thenReturn(List.of(earlier));
        assertThatThrownBy(() -> service.change(user, "Older1234x", true)).hasMessageContaining("not used recently");
    }

    @Test
    void withoutHistoryNothingIsRemembered() {
        var user = user("random-invite-secret");
        service.change(user, "Chosen123x", false);
        verifyNoInteractions(history);
    }

    @Test
    void weakPasswordsAreRefusedBeforeAnythingChanges() {
        var user = user("Old12345x");
        var before = user.getPassword();
        assertThatThrownBy(() -> service.change(user, "short", true)).isInstanceOf(IllegalArgumentException.class);
        assertThat(user.getPassword()).isEqualTo(before);
    }
}

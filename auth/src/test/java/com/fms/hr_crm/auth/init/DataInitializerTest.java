package com.fms.hr_crm.auth.init;

import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DataInitializerTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    private void run(boolean demo, String email, String password) {
        when(passwordEncoder.encode(any())).thenReturn("hashed");
        new DataInitializer(userRepository, passwordEncoder, demo, email, password)
                .run(new DefaultApplicationArguments());
    }

    @Test
    void seedsDemoUsersWhenEnabledAndEmpty() {
        run(true, "", "");
        verify(userRepository, times(3)).save(any(User.class));
    }

    @Test
    void createsOnlyTheBootstrapAdminOutsideLocal() {
        run(false, "admin@acme.test", "Strong-Pass-1");

        var captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("admin@acme.test");
        assertThat(captor.getValue().getRole()).isEqualTo(UserRole.PLATFORM_ADMIN);
        assertThat(captor.getValue().isMustChangePassword()).isTrue();
    }

    @Test
    void createsNobodyWithoutBootstrapCredentials() {
        run(false, "", "");
        verify(userRepository, never()).save(any());
    }

    @Test
    void doesNothingWhenUsersExist() {
        when(userRepository.count()).thenReturn(4L);
        run(true, "admin@acme.test", "Strong-Pass-1");
        verify(userRepository, never()).save(any());
    }
}

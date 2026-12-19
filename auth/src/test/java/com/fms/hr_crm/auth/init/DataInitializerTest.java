package com.fms.hr_crm.auth.init;

import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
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
    void seedsTheDemoOwnerWhenEnabledAndEmpty() {
        // the demo tenant and its users come from the platform module's DemoTenantSeeder
        run(true, "", "");
        verify(userRepository, times(1)).save(argThat(u -> "owner@hrcrm.local".equals(u.getEmail())));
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
    void demoUsersAreNotSeededWhenUsersExist() {
        when(userRepository.count()).thenReturn(4L);
        run(true, "admin@acme.test", "Strong-Pass-1");
        verify(userRepository, never()).save(any());
    }

    @Test
    void createsTheBootstrapAdminWhenOnlyAgencyUsersExist() {
        when(userRepository.count()).thenReturn(3L);
        when(userRepository.existsByUserType(UserType.PLATFORM)).thenReturn(false);
        run(false, "admin@acme.test", "Strong-Pass-1");
        verify(userRepository).save(argThat(u -> "admin@acme.test".equals(u.getEmail())
                && u.getUserType() == UserType.PLATFORM));
    }

    @Test
    void doesNothingWhenAPlatformAdminExists() {
        when(userRepository.existsByUserType(UserType.PLATFORM)).thenReturn(true);
        run(false, "admin@acme.test", "Strong-Pass-1");
        verify(userRepository, never()).save(any());
    }

    @Test
    void neverTakesOverAnExistingAccountWithTheSameEmail() {
        when(userRepository.existsByUserType(UserType.PLATFORM)).thenReturn(false);
        when(userRepository.existsByNormalizedEmail("admin@acme.test")).thenReturn(true);
        run(false, "Admin@Acme.test", "Strong-Pass-1");
        verify(userRepository, never()).save(any());
    }
}

package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.client.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.tenant.model.dto.request.CreateUserRequest;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class UserManagementServiceTest {

    private final TenantUserRepository repo = mock(TenantUserRepository.class);
    private final AuthProvisionService auth = mock(AuthProvisionService.class);
    private final LicenseGuard guard = mock(LicenseGuard.class);
    private final UserManagementService service = new UserManagementService(repo, auth, guard);
    private final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(repo.save(any(TenantUser.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createUserStoresTheAuthUserId() {
        var authId = UUID.randomUUID();
        when(auth.createTenantUser(eq(tenant), any(), eq("Secret123!"))).thenReturn(authId);
        var response = service.createUser(tenant,
                new CreateUserRequest("Ravi", "A", "ravi@x.local", "Secret123!", TenantUserRole.AGENT, null));
        assertThat(response.authUserId()).isEqualTo(authId);
        verify(guard).assertCanAdd(tenant, TenantUserRole.AGENT);
    }

    @Test
    void createUserStopsWhenLicenceLimitReached() {
        doThrow(new IllegalStateException("Licence limit reached")).when(guard).assertCanAdd(tenant, TenantUserRole.AGENT);
        assertThatThrownBy(() -> service.createUser(tenant,
                new CreateUserRequest("Ravi", "A", "ravi@x.local", "Secret123!", TenantUserRole.AGENT, null)))
                .isInstanceOf(IllegalStateException.class);
        verify(auth, never()).createTenantUser(any(), any(), any());
        verify(repo, never()).save(any());
    }

    @Test
    void provisionExistingUserCreatesAdminProfile() {
        var authId = UUID.randomUUID();
        service.provisionExistingUser(new ProvisionTenantUserRequest(tenant, authId, "a@x.local", "Asha", "A", "ADMIN"));
        var captor = ArgumentCaptor.forClass(TenantUser.class);
        verify(repo).save(captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo(TenantUserRole.ADMIN);
        assertThat(captor.getValue().getAuthUserId()).isEqualTo(authId);
    }

    @Test
    void provisionExistingUserIsIdempotent() {
        var authId = UUID.randomUUID();
        when(repo.existsByAuthUserIdAndTenantId(authId, tenant)).thenReturn(true);
        service.provisionExistingUser(new ProvisionTenantUserRequest(tenant, authId, "a@x.local", "Asha", "A", "ADMIN"));
        verify(repo, never()).save(any());
    }
}

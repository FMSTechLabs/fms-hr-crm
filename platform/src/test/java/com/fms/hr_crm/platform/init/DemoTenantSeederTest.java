package com.fms.hr_crm.platform.init;

import com.fms.hr_crm.common.api.auth.RegisterUserRequest;
import com.fms.hr_crm.common.api.auth.RegisterUserResponse;
import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.api.tenant.TenantUserApi;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.TenantService;
import com.fms.hr_crm.platform.service.TenantStatusService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class DemoTenantSeederTest {

    private final TenantRepository tenantRepository = mock(TenantRepository.class);
    private final TenantService tenantService = mock(TenantService.class);
    private final TenantStatusService tenantStatusService = mock(TenantStatusService.class);
    private final UserAccountApi userAccountApi = mock(UserAccountApi.class);
    private final TenantUserApi tenantUserApi = mock(TenantUserApi.class);

    private DemoTenantSeeder seeder(boolean enabled) {
        return new DemoTenantSeeder(enabled, tenantRepository, tenantService, tenantStatusService, userAccountApi, tenantUserApi);
    }

    @Test
    void createsAnActiveDemoTenantWithAdminAndAgentActingAsTheOwner() {
        var tenantId = UUID.randomUUID();
        var agentId = UUID.randomUUID();
        var tenant = mock(TenantResponse.class);
        when(tenant.id()).thenReturn(tenantId);
        when(tenant.name()).thenReturn("Demo Agency");
        when(tenantService.createTenant(any(CreateTenantRequest.class), any())).thenAnswer(inv -> {
            assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("owner@hrcrm.local");
            return tenant;
        });
        when(userAccountApi.registerUser(any())).thenReturn(new RegisterUserResponse(agentId));
        var adminId = UUID.randomUUID();
        when(userAccountApi.findUserIdByEmail("admin@demo.local")).thenReturn(java.util.Optional.of(adminId));

        seeder(true).run(new DefaultApplicationArguments());

        verify(tenantService).createTenant(argThat(r -> r.adminEmail().equals("admin@demo.local")), eq("owner@hrcrm.local"));
        verify(tenantStatusService).activate(tenantId, "owner@hrcrm.local");
        verify(userAccountApi).acceptInvitationForSeed(eq(adminId), any());
        verify(userAccountApi).registerUser(argThat((RegisterUserRequest r) ->
                r.email().equals("recruiter@demo.local") && r.role().equals("TENANT_AGENT") && tenantId.equals(r.tenantId())));
        verify(tenantUserApi).provisionTenantUser(new ProvisionTenantUserRequest(tenantId, agentId,
                "recruiter@demo.local", "John", "Doe", "AGENT", false));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void doesNothingWhenDisabled() {
        seeder(false).run(new DefaultApplicationArguments());
        verifyNoInteractions(tenantService, userAccountApi);
    }

    @Test
    void doesNothingWhenOtherTenantsExist() {
        when(tenantRepository.count()).thenReturn(1L);
        when(tenantRepository.findByName("Demo Agency")).thenReturn(java.util.Optional.empty());
        seeder(true).run(new DefaultApplicationArguments());
        verifyNoInteractions(tenantService, userAccountApi);
    }

    @Test
    void reseedsTheDemoProfilesIntoAnExistingDemoTenant() {
        var tenant = new com.fms.hr_crm.platform.model.entity.Tenant();
        tenant.setId(UUID.randomUUID());
        var adminId = UUID.randomUUID();
        when(tenantRepository.count()).thenReturn(1L);
        when(tenantRepository.findByName("Demo Agency")).thenReturn(java.util.Optional.of(tenant));
        when(userAccountApi.findUserIdByEmail("admin@demo.local")).thenReturn(java.util.Optional.of(adminId));
        when(userAccountApi.findUserIdByEmail("recruiter@demo.local")).thenReturn(java.util.Optional.empty());

        seeder(true).run(new DefaultApplicationArguments());

        verify(tenantUserApi).provisionTenantUser(new ProvisionTenantUserRequest(tenant.getId(), adminId,
                "admin@demo.local", "Tenant", "Admin", "ADMIN", false));
        verifyNoMoreInteractions(tenantUserApi);
        verifyNoInteractions(tenantService);
    }
}

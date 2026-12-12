package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.client.auth.AuthServiceClient;
import com.fms.hr_crm.common.client.auth.RegisterUserResponse;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.TenantAdminRequest;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class AuthProvisionServiceTest {

    private final AuthServiceClient client = mock(AuthServiceClient.class);
    private final AuthProvisionService service = new AuthProvisionService(client);

    @Test
    void createFirstAdminRegistersTenantAdminAndReturnsId() {
        var tenant = UUID.randomUUID();
        var id = UUID.randomUUID();
        when(client.registerUser(argThat(r -> r.role().equals("TENANT_ADMIN") && tenant.equals(r.tenantId()))))
                .thenReturn(new RegisterUserResponse(id));
        var result = service.createFirstAdmin(tenant,
                new CreateTenantRequest("Acme", TenantPlan.STARTER, "a@acme.local", "A", "B", "Password1!"));
        assertThat(result).isEqualTo(id);
    }

    @Test
    void createTenantAdminReturnsId() {
        var id = UUID.randomUUID();
        when(client.registerUser(argThat(r -> r.email().equals("b@acme.local")))).thenReturn(new RegisterUserResponse(id));
        var result = service.createTenantAdmin(UUID.randomUUID(), new TenantAdminRequest("b@acme.local", "B", "C", "Password1!"));
        assertThat(result).isEqualTo(id);
    }
}

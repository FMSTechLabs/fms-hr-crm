package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.api.tenant.TenantUserApi;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TenantUserProvisionServiceTest {

    private final TenantUserApi client = mock(TenantUserApi.class);
    private final TenantUserProvisionService service = new TenantUserProvisionService(client);

    @Test
    void sendsAdminProfileToTenantService() {
        var tenant = UUID.randomUUID();
        var authId = UUID.randomUUID();
        service.provisionAdminProfile(tenant, authId, "a@x.local", "Asha", "A");
        verify(client).provisionTenantUser(new ProvisionTenantUserRequest(tenant, authId, "a@x.local", "Asha", "A", "ADMIN", true));
    }

    @Test
    void theFirstAdminBecomesTheOwner() {
        var tenant = UUID.randomUUID();
        var authId = UUID.randomUUID();
        service.createAdminProfile(tenant, authId, "o@x.local", "Olu", "O");
        verify(client).provisionTenantUser(new ProvisionTenantUserRequest(tenant, authId, "o@x.local", "Olu", "O", "OWNER", true));
    }

    @Test
    void tenantServiceFailureDoesNotBreakTenantCreation() {
        doThrow(new RuntimeException("down")).when(client).provisionTenantUser(any());
        assertThatCode(() -> service.provisionAdminProfile(UUID.randomUUID(), UUID.randomUUID(), "a@x.local", "A", "B"))
                .doesNotThrowAnyException();
    }

    @Test
    void createAdminProfileReportsFailuresSoProvisioningCanRetry() {
        doThrow(new RuntimeException("down")).when(client).provisionTenantUser(any());
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> service.createAdminProfile(UUID.randomUUID(), UUID.randomUUID(), "a@x.local", "A", "B"))
                .hasMessage("down");
    }
}

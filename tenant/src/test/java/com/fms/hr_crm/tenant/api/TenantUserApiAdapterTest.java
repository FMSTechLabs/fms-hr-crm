package com.fms.hr_crm.tenant.api;

import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.tenant.service.UserManagementService;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TenantUserApiAdapterTest {

    private final UserManagementService userManagementService = mock(UserManagementService.class);
    private final TenantUserApiAdapter adapter = new TenantUserApiAdapter(userManagementService);

    @Test
    void delegatesToUserManagement() {
        var request = new ProvisionTenantUserRequest(UUID.randomUUID(), UUID.randomUUID(),
                "admin@x.local", "A", "Admin", "ADMIN");

        adapter.provisionTenantUser(request);

        verify(userManagementService).provisionExistingUser(request);
    }
}

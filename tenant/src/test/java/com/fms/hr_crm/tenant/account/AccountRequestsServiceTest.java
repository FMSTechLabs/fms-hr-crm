package com.fms.hr_crm.tenant.account;

import com.fms.hr_crm.common.api.platform.TenantAccountApi;
import com.fms.hr_crm.tenant.model.dto.account.CreateAccountRequest;
import com.fms.hr_crm.tenant.security.TenantUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AccountRequestsServiceTest {

    private final TenantAccountApi api = mock(TenantAccountApi.class);
    private final AccountRequestsService service = new AccountRequestsService(api);
    private final UUID tenant = UUID.randomUUID();

    private TenantUser user(String role) {
        return new TenantUser(UUID.randomUUID(), role.toLowerCase() + "@acme.local", role, tenant, "TENANT", null);
    }

    @Test
    void anAdminMayAskForSupportButNotToExportOrClose() {
        var admin = user("TENANT_ADMIN");
        service.create(admin, new CreateAccountRequest("support", "Help", null));
        verify(api).createRequest(tenant, "tenant_admin@acme.local", "SUPPORT", "Help", null);

        assertThatThrownBy(() -> service.create(admin, new CreateAccountRequest("DATA_EXPORT", null, null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.create(admin, new CreateAccountRequest("cancellation", null, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void anOwnerMayAskToExportOrCloseAndWithdraw() {
        var owner = user("TENANT_OWNER");
        service.create(owner, new CreateAccountRequest("CANCELLATION", null, "Moving on"));
        verify(api).createRequest(tenant, "tenant_owner@acme.local", "CANCELLATION", null, "Moving on");

        var id = UUID.randomUUID();
        service.withdraw(owner, id);
        verify(api).withdrawRequest(tenant, id, "tenant_owner@acme.local");
    }

    @Test
    void listsAndHistoryAreThisTenants() {
        service.list(tenant);
        service.auditHistory(tenant, 0, 20);
        verify(api).requests(tenant);
        verify(api).auditHistory(tenant, 0, 20);
    }
}

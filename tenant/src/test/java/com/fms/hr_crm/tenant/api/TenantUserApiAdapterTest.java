package com.fms.hr_crm.tenant.api;

import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.tenant.service.UserManagementService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class TenantUserApiAdapterTest {

    private final UserManagementService userManagementService = mock(UserManagementService.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final TenantUserApiAdapter adapter = new TenantUserApiAdapter(userManagementService, transactions);

    @Test
    void createsTheProfileInsideTheTenantInANewTransaction() {
        var request = new ProvisionTenantUserRequest(UUID.randomUUID(), UUID.randomUUID(),
                "admin@x.local", "A", "Admin", "ADMIN", true);
        var tenantDuringTransaction = new AtomicReference<UUID>();
        when(transactions.getTransaction(any())).thenAnswer(inv -> {
            tenantDuringTransaction.set(TenantContext.currentTenantId().orElse(null));
            return new SimpleTransactionStatus();
        });

        adapter.provisionTenantUser(request);

        verify(userManagementService).provisionExistingUser(request);
        verify(transactions).getTransaction(argThat((TransactionDefinition d) ->
                d.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        assertThat(tenantDuringTransaction.get()).isEqualTo(request.tenantId());
        assertThat(TenantContext.current()).isEmpty();
    }
}

package com.fms.hr_crm.tenant.listener;

import com.fms.hr_crm.common.api.auth.InvitationAcceptedEvent;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.tenant.service.UserManagementService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class InvitationAcceptedListenerTest {

    private final UserManagementService users = mock(UserManagementService.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final InvitationAcceptedListener listener = new InvitationAcceptedListener(users, transactions);

    @Test
    void activatesTheProfileInsideTheUsersTenant() {
        var tenant = UUID.randomUUID();
        var userId = UUID.randomUUID();
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        var seenTenant = new AtomicReference<UUID>();
        doAnswer(inv -> {
            seenTenant.set(TenantContext.currentTenantId().orElse(null));
            return null;
        }).when(users).activateInvitedUser(tenant, userId);

        listener.onInvitationAccepted(new InvitationAcceptedEvent(userId, tenant, "a@x.local"));

        assertThat(seenTenant.get()).isEqualTo(tenant);
        assertThat(TenantContext.currentTenantId()).isEmpty();
    }

    @Test
    void ignoresPlatformStaff() {
        listener.onInvitationAccepted(new InvitationAcceptedEvent(UUID.randomUUID(), null, "staff@x.local"));
        verifyNoInteractions(users, transactions);
    }

    @Test
    void aFailureIsLoggedNotThrown() {
        var tenant = UUID.randomUUID();
        var userId = UUID.randomUUID();
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        doThrow(new IllegalStateException("db down")).when(users).activateInvitedUser(tenant, userId);
        assertThatCode(() -> listener.onInvitationAccepted(new InvitationAcceptedEvent(userId, tenant, "a@x.local")))
                .doesNotThrowAnyException();
    }
}

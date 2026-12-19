package com.fms.hr_crm.tenant.notify;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.api.platform.TenantStatusResponse;
import com.fms.hr_crm.common.event.UserNotificationEvent;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TenantNotifierTest {

    private final TenantUserRepository users = mock(TenantUserRepository.class);
    private final TenantDirectoryApi directory = mock(TenantDirectoryApi.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final TenantNotifier notifier = new TenantNotifier(users, directory, publisher);
    private final UUID tenant = UUID.randomUUID();

    private TenantUser user(UUID authId, UserStatus status) {
        var u = TenantUser.builder().id(UUID.randomUUID()).tenantId(tenant).authUserId(authId).email("a@x.local")
                .status(status).build();
        when(users.findByIdAndTenantId(u.getId(), tenant)).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    void activeColleaguesAreNotifiedWithTheAgencyName() {
        var auth = UUID.randomUUID();
        var u = user(auth, UserStatus.ACTIVE);
        when(directory.getTenantStatus(tenant)).thenReturn(new TenantStatusResponse(tenant, "ACTIVE", "Acme"));
        assertThat(notifier.notify(tenant, u.getId(), "LEAD_ASSIGNED", "t", "b", "/tenant/leads")).isTrue();
        verify(publisher).publishEvent(argThat((Object e) -> e instanceof UserNotificationEvent n
                && n.userId().equals(auth) && "Acme".equals(n.brandName()) && n.email().equals("a@x.local")));
    }

    @Test
    void nobodyWithoutAnActiveSignInIsNotified() {
        var invited = user(UUID.randomUUID(), UserStatus.INVITED);
        var noLogin = user(null, UserStatus.ACTIVE);
        assertThat(notifier.notify(tenant, invited.getId(), "X", "t", null, null)).isFalse();
        assertThat(notifier.notify(tenant, noLogin.getId(), "X", "t", null, null)).isFalse();
        assertThat(notifier.notify(tenant, null, "X", "t", null, null)).isFalse();
        assertThat(notifier.notify(tenant, UUID.randomUUID(), "X", "t", null, null)).isFalse();
        verify(publisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void aMissingAgencyNameStillNotifies() {
        var u = user(UUID.randomUUID(), UserStatus.ACTIVE);
        when(directory.getTenantStatus(tenant)).thenThrow(new IllegalStateException("down"));
        assertThat(notifier.notify(tenant, u.getId(), "X", "t", null, null)).isTrue();
    }
}

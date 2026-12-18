package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.auth.InviteUserResponse;
import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.platform.model.dto.TenantAdminRequest;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class AuthProvisionServiceTest {

    private final UserAccountApi client = mock(UserAccountApi.class);
    private final AuthProvisionService service = new AuthProvisionService(client);

    @Test
    void inviteFirstAdminInvitesTheTenantOwnerAndReturnsTheId() {
        var tenant = UUID.randomUUID();
        var id = UUID.randomUUID();
        when(client.inviteFirstOwner(tenant, "a@acme.local", "A", "B", "admin@platform.local"))
                .thenReturn(new InviteUserResponse(id, LocalDateTime.now()));
        assertThat(service.inviteFirstAdmin(tenant, "a@acme.local", "A", "B", "admin@platform.local")).isEqualTo(id);
        verify(client, never()).registerUser(any());
    }

    @Test
    void aFirstOwnerWithoutKnownCreatorIsRecordedAsPlatform() {
        var tenant = UUID.randomUUID();
        when(client.inviteFirstOwner(tenant, "a@acme.local", "A", "B", "platform")).thenReturn(null);
        assertThat(service.inviteFirstAdmin(tenant, "a@acme.local", "A", "B", null)).isNull();
        verify(client).inviteFirstOwner(tenant, "a@acme.local", "A", "B", "platform");
    }

    @Test
    void inviteTenantAdminReturnsTheId() {
        var id = UUID.randomUUID();
        when(client.inviteUser(argThat(r -> r.email().equals("b@acme.local"))))
                .thenReturn(new InviteUserResponse(id, LocalDateTime.now()));
        assertThat(service.inviteTenantAdmin(UUID.randomUUID(), new TenantAdminRequest("b@acme.local", "B", "C")))
                .isEqualTo(id);
    }
}

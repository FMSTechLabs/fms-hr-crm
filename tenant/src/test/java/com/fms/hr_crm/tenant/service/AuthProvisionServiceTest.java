package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.api.auth.InviteUserRequest;
import com.fms.hr_crm.common.api.auth.InviteUserResponse;
import com.fms.hr_crm.common.api.auth.SetUserStatusRequest;
import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.tenant.mapper.RoleMapper;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthProvisionServiceTest {

    private final UserAccountApi api = mock(UserAccountApi.class);
    private final AuthProvisionService service = new AuthProvisionService(api, new RoleMapper());
    private final UUID tenant = UUID.randomUUID();

    private TenantUser user(UUID authUserId) {
        return TenantUser.builder().tenantId(tenant).authUserId(authUserId).firstName("Ravi").lastName("A")
                .email("ravi@x.local").role(TenantUserRole.AGENT).build();
    }

    @Test
    void inviteSendsTheMappedRoleAndReturnsTheLoginId() {
        var authId = UUID.randomUUID();
        when(api.inviteUser(any())).thenReturn(new InviteUserResponse(authId, java.time.LocalDateTime.now()));

        assertThat(service.inviteTenantUser(tenant, user(null))).isEqualTo(authId);
        var request = ArgumentCaptor.forClass(InviteUserRequest.class);
        verify(api).inviteUser(request.capture());
        assertThat(request.getValue().tenantId()).isEqualTo(tenant);
        assertThat(request.getValue().userType()).isEqualTo("TENANT");
    }

    @Test
    void invitationCallsNeedALogin() {
        var authId = UUID.randomUUID();
        service.resendInvitation(user(authId));
        service.revokeInvitation(user(authId));
        verify(api).resendInvitation(authId);
        verify(api).revokeInvitation(authId);
        assertThatThrownBy(() -> service.resendInvitation(user(null))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void statusAndDeleteFollowTheProfile() {
        var authId = UUID.randomUUID();
        service.syncLoginStatus(user(authId), UserStatus.SUSPENDED);
        service.deleteLogin(user(authId));
        verify(api).setUserStatus(new SetUserStatusRequest(authId, "SUSPENDED"));
        verify(api).deleteUser(authId);

        service.syncLoginStatus(user(null), UserStatus.SUSPENDED);
        service.deleteLogin(user(null));
        verifyNoMoreInteractions(api);
    }
}

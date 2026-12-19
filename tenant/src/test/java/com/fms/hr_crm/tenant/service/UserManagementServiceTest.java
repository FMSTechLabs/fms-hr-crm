package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.tenant.model.dto.request.CreateUserRequest;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.dto.request.UpdateUserRequest;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import org.mockito.InOrder;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class UserManagementServiceTest {

    private final TenantUserRepository repo = mock(TenantUserRepository.class);
    private final AuthProvisionService auth = mock(AuthProvisionService.class);
    private final LicenseGuard guard = mock(LicenseGuard.class);
    private final com.fms.hr_crm.tenant.repository.CustomRoleRepository customRoles =
            mock(com.fms.hr_crm.tenant.repository.CustomRoleRepository.class);
    private final com.fms.hr_crm.tenant.security.TenantAccessResolver accessResolver =
            mock(com.fms.hr_crm.tenant.security.TenantAccessResolver.class);
    private final UserManagementService service = new UserManagementService(repo, auth, guard, customRoles, accessResolver,
            org.mockito.Mockito.mock(com.fms.hr_crm.tenant.account.TenantAuditRecorder.class));
    private final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(repo.save(any(TenantUser.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createUserInvitesThePersonAndStoresTheAuthUserId() {
        var authId = UUID.randomUUID();
        when(auth.inviteTenantUser(eq(tenant), any())).thenReturn(authId);
        var response = service.createUser(tenant,
                new CreateUserRequest("Ravi", "A", "ravi@x.local", TenantUserRole.AGENT, null));
        assertThat(response.authUserId()).isEqualTo(authId);
        assertThat(response.status()).isEqualTo(UserStatus.INVITED);
        verify(guard).assertCanAdd(tenant, TenantUserRole.AGENT);
    }

    @Test
    void createUserStopsWhenLicenceLimitReached() {
        doThrow(new IllegalStateException("Licence limit reached")).when(guard).assertCanAdd(tenant, TenantUserRole.AGENT);
        assertThatThrownBy(() -> service.createUser(tenant,
                new CreateUserRequest("Ravi", "A", "ravi@x.local", TenantUserRole.AGENT, null)))
                .isInstanceOf(IllegalStateException.class);
        verify(auth, never()).inviteTenantUser(any(), any());
        verify(repo, never()).save(any());
    }

    @Test
    void provisionExistingUserCreatesAdminProfile() {
        var authId = UUID.randomUUID();
        service.provisionExistingUser(new ProvisionTenantUserRequest(tenant, authId, "a@x.local", "Asha", "A", "ADMIN", true));
        var captor = ArgumentCaptor.forClass(TenantUser.class);
        verify(repo).save(captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo(TenantUserRole.ADMIN);
        assertThat(captor.getValue().getAuthUserId()).isEqualTo(authId);
        assertThat(captor.getValue().getStatus()).isEqualTo(UserStatus.INVITED);
    }

    @Test
    void provisionExistingUserIsIdempotent() {
        var authId = UUID.randomUUID();
        when(repo.existsByAuthUserIdAndTenantId(authId, tenant)).thenReturn(true);
        service.provisionExistingUser(new ProvisionTenantUserRequest(tenant, authId, "a@x.local", "Asha", "A", "ADMIN", false));
        verify(repo, never()).save(any());
    }

    private TenantUser existing(UUID id) {
        return existing(id, UserStatus.ACTIVE);
    }

    private TenantUser existing(UUID id, UserStatus status) {
        var user = TenantUser.builder().tenantId(tenant).authUserId(UUID.randomUUID()).firstName("Ravi").lastName("A")
                .email("ravi@x.local").role(TenantUserRole.AGENT).status(status).build();
        user.setId(id);
        when(repo.findByIdAndTenantId(id, tenant)).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void deleteUserDeletesTheLoginThenAnonymisesTheProfile() {
        var id = UUID.randomUUID();
        var user = existing(id);

        service.deleteUser(tenant, id);

        InOrder order = inOrder(auth, repo);
        order.verify(auth).deleteLogin(user);
        order.verify(repo).save(user);
        verify(repo, never()).delete(any());
        assertThat(user.getStatus()).isEqualTo(UserStatus.DELETED);
        assertThat(user.getEmail()).endsWith("@deleted.invalid");
    }

    @Test
    void deleteUserKeepsTheProfileWhenTheLoginCannotBeDeleted() {
        var id = UUID.randomUUID();
        var user = existing(id);
        doThrow(new IllegalStateException("auth down")).when(auth).deleteLogin(user);

        assertThatThrownBy(() -> service.deleteUser(tenant, id)).isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void aDeletedUserIsNotFound() {
        var id = UUID.randomUUID();
        existing(id, UserStatus.DELETED);
        assertThatThrownBy(() -> service.getUser(tenant, id))
                .isInstanceOf(com.fms.hr_crm.tenant.exception.ResourceNotFoundException.class);
    }

    @Test
    void theLastActiveAdminCannotBeRemovedDemotedOrBlocked() {
        var id = UUID.randomUUID();
        var admin = existing(id);
        admin.setRole(TenantUserRole.ADMIN);
        when(repo.countByTenantIdAndRoleInAndStatus(eq(tenant), any(), eq(UserStatus.ACTIVE))).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteUser(tenant, id)).hasMessageContaining("only active admin");
        assertThatThrownBy(() -> service.updateUser(tenant, id,
                new UpdateUserRequest(null, null, TenantUserRole.AGENT, null, null))).hasMessageContaining("only active admin");
        assertThatThrownBy(() -> service.updateUser(tenant, id,
                new UpdateUserRequest(null, null, null, UserStatus.SUSPENDED, null))).hasMessageContaining("only active admin");
        verifyNoInteractions(auth);

        when(repo.countByTenantIdAndRoleInAndStatus(eq(tenant), any(), eq(UserStatus.ACTIVE))).thenReturn(2L);
        service.updateUser(tenant, id, new UpdateUserRequest(null, null, null, UserStatus.SUSPENDED, null));
        verify(auth).syncLoginStatus(admin, UserStatus.SUSPENDED);
    }

    @Test
    void theOnlyOwnerStaysAnOwner() {
        var id = UUID.randomUUID();
        var owner = existing(id);
        owner.setRole(TenantUserRole.OWNER);
        when(repo.countByTenantIdAndRoleAndStatus(tenant, TenantUserRole.OWNER, UserStatus.ACTIVE)).thenReturn(1L);
        when(repo.countByTenantIdAndRoleInAndStatus(eq(tenant), any(), eq(UserStatus.ACTIVE))).thenReturn(3L);

        assertThatThrownBy(() -> service.updateUser(tenant, id,
                new UpdateUserRequest(null, null, TenantUserRole.ADMIN, null, null))).hasMessageContaining("only owner");
        assertThatThrownBy(() -> service.deleteUser(tenant, id)).hasMessageContaining("only owner");
        verifyNoInteractions(auth);
    }

    @Test
    void aRoleChangeChecksSeatsUpdatesTheLoginAndDropsTheCustomRole() {
        var id = UUID.randomUUID();
        var user = existing(id);
        user.setCustomRoleId(UUID.randomUUID());

        service.updateUser(tenant, id, new UpdateUserRequest(null, null, TenantUserRole.VIEWER, null, null));

        verify(guard).assertCanChange(tenant, TenantUserRole.AGENT, TenantUserRole.VIEWER);
        verify(auth).syncLoginRole(user, TenantUserRole.VIEWER);
        assertThat(user.getRole()).isEqualTo(TenantUserRole.VIEWER);
        assertThat(user.getCustomRoleId()).isNull();
        verify(accessResolver).evictTenant(tenant);
    }

    @Test
    void aCustomRoleMustMatchTheUsersRole() {
        var id = UUID.randomUUID();
        var user = existing(id);
        var agentRole = new com.fms.hr_crm.tenant.model.entity.CustomRole();
        agentRole.setId(UUID.randomUUID());
        agentRole.setName("Junior agent");
        agentRole.setBaseRole(TenantUserRole.AGENT);
        var viewerRole = new com.fms.hr_crm.tenant.model.entity.CustomRole();
        viewerRole.setId(UUID.randomUUID());
        viewerRole.setName("Auditor");
        viewerRole.setBaseRole(TenantUserRole.VIEWER);
        when(customRoles.findByIdAndTenantId(agentRole.getId(), tenant)).thenReturn(Optional.of(agentRole));
        when(customRoles.findByIdAndTenantId(viewerRole.getId(), tenant)).thenReturn(Optional.of(viewerRole));

        assertThat(service.setCustomRole(tenant, id, agentRole.getId()).customRoleId()).isEqualTo(agentRole.getId());
        assertThatThrownBy(() -> service.setCustomRole(tenant, id, viewerRole.getId()))
                .isInstanceOf(IllegalArgumentException.class);
        service.setCustomRole(tenant, id, null);
        assertThat(user.getCustomRoleId()).isNull();
    }

    @Test
    void statusCannotBeSetToDeletedByUpdate() {
        var id = UUID.randomUUID();
        existing(id);
        assertThatThrownBy(() -> service.updateUser(tenant, id,
                new UpdateUserRequest(null, null, null, UserStatus.DELETED, null))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updatingTheStatusAlsoUpdatesTheLogin() {
        var id = UUID.randomUUID();
        var user = existing(id);

        service.updateUser(tenant, id, new UpdateUserRequest(null, null, null, UserStatus.SUSPENDED, null));

        verify(auth).syncLoginStatus(user, UserStatus.SUSPENDED);
        assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
    }

    @Test
    void updatingOtherFieldsLeavesTheLoginAlone() {
        var id = UUID.randomUUID();
        existing(id);

        service.updateUser(tenant, id, new UpdateUserRequest("Ravi", "B", null, UserStatus.ACTIVE, null));

        verify(auth, never()).syncLoginStatus(any(), any());
    }

    @Test
    void resendInvitationAsksAuthForANewLink() {
        var id = UUID.randomUUID();
        var user = existing(id, UserStatus.INVITED);
        service.resendInvitation(tenant, id);
        verify(auth).resendInvitation(user);
    }

    @Test
    void resendIsRefusedOnceTheInvitationIsAccepted() {
        var id = UUID.randomUUID();
        existing(id);
        assertThatThrownBy(() -> service.resendInvitation(tenant, id)).isInstanceOf(IllegalStateException.class);
        verify(auth, never()).resendInvitation(any());
    }

    @Test
    void revokeInvitationRemovesTheLoginThenTheProfile() {
        var id = UUID.randomUUID();
        var user = existing(id, UserStatus.INVITED);
        service.revokeInvitation(tenant, id);
        InOrder order = inOrder(auth, repo);
        order.verify(auth).revokeInvitation(user);
        order.verify(repo).delete(user);
    }

    @Test
    void deletingAnInvitedUserRevokesTheInvitation() {
        var id = UUID.randomUUID();
        var user = existing(id, UserStatus.INVITED);
        service.deleteUser(tenant, id);
        verify(auth).revokeInvitation(user);
        verify(auth, never()).syncLoginStatus(any(), any());
        verify(repo).delete(user);
    }

    @Test
    void theStatusOfAnInvitedUserCannotBeSetByHand() {
        var id = UUID.randomUUID();
        existing(id, UserStatus.INVITED);
        assertThatThrownBy(() -> service.updateUser(tenant, id,
                new UpdateUserRequest(null, null, null, UserStatus.ACTIVE, null)))
                .isInstanceOf(IllegalStateException.class);
        verify(auth, never()).syncLoginStatus(any(), any());
    }

    @Test
    void activateInvitedUserMarksTheProfileActive() {
        var authId = UUID.randomUUID();
        var user = TenantUser.builder().tenantId(tenant).authUserId(authId).email("ravi@x.local")
                .role(TenantUserRole.AGENT).status(UserStatus.INVITED).build();
        when(repo.findByAuthUserIdAndTenantId(authId, tenant)).thenReturn(Optional.of(user));
        service.activateInvitedUser(tenant, authId);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        verify(repo).save(user);
    }

    @Test
    void activateInvitedUserIgnoresUnknownOrActiveProfiles() {
        var authId = UUID.randomUUID();
        when(repo.findByAuthUserIdAndTenantId(authId, tenant)).thenReturn(Optional.empty());
        service.activateInvitedUser(tenant, authId);
        verify(repo, never()).save(any());
    }
}

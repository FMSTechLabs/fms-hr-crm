package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.common.api.auth.InviteUserRequest;
import com.fms.hr_crm.common.api.auth.SetUserStatusRequest;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.common.model.UserType;
import com.fms.hr_crm.tenant.mapper.RoleMapper;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Encapsulates all user-provisioning calls to the auth module (through {@link UserAccountApi}).
 * Services call this instead of calling {@link UserAccountApi} inline.
 * Role strings match the auth-service's UserRole enum values.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthProvisionService {

    private final UserAccountApi userAccountApi;
    private final RoleMapper roleMapper;

    /**
     * Invites a tenant user: auth creates a login that cannot sign in yet and emails them a link to choose their
     * password.
     *
     * @return the new auth user id (the {@code userId} that appears in the user's JWT)
     */
    public UUID inviteTenantUser(UUID tenantId, TenantUser tenantUser) {
        log.info("Inviting user {} to tenant {}", tenantUser.getEmail(), tenantId);
        var response = userAccountApi.inviteUser(new InviteUserRequest(
                tenantUser.getEmail(),
                tenantUser.getFirstName(),
                tenantUser.getLastName(),
                roleMapper.toUserRole(tenantUser.getRole()).name(),
                UserType.TENANT.name(),
                tenantId
        ));
        return response != null ? response.userId() : null;
    }

    /** Sends a new invitation link; the previous one stops working. */
    public void resendInvitation(TenantUser tenantUser) {
        log.info("Resending invitation of {}", tenantUser.getEmail());
        userAccountApi.resendInvitation(requireLogin(tenantUser));
    }

    /** Withdraws the invitation and removes the login it created. */
    public void revokeInvitation(TenantUser tenantUser) {
        log.info("Revoking invitation of {}", tenantUser.getEmail());
        userAccountApi.revokeInvitation(requireLogin(tenantUser));
    }

    private UUID requireLogin(TenantUser tenantUser) {
        if (tenantUser.getAuthUserId() == null) {
            throw new IllegalStateException("User " + tenantUser.getEmail() + " has no login");
        }
        return tenantUser.getAuthUserId();
    }

    /** Gives the login the role that matches the profile's; the user's sessions end. */
    public void syncLoginRole(TenantUser tenantUser, TenantUserRole role) {
        if (tenantUser.getAuthUserId() == null) {
            log.warn("Tenant user {} has no login to update", tenantUser.getId());
            return;
        }
        var loginRole = roleMapper.toUserRole(role).name();
        log.info("Setting login role of {} to {}", tenantUser.getEmail(), loginRole);
        userAccountApi.setUserRole(tenantUser.getAuthUserId(), loginRole);
    }

    /** Soft-deletes the login: anonymised, can never sign in again. */
    public void deleteLogin(TenantUser tenantUser) {
        if (tenantUser.getAuthUserId() == null) {
            log.warn("Tenant user {} has no login to delete", tenantUser.getId());
            return;
        }
        log.info("Deleting login of {}", tenantUser.getEmail());
        userAccountApi.deleteUser(tenantUser.getAuthUserId());
    }

    /**
     * Makes the user's login follow their tenant status: anything but ACTIVE blocks login and signs them out.
     * Does nothing for a profile without a login.
     */
    public void syncLoginStatus(TenantUser tenantUser, UserStatus status) {
        if (tenantUser.getAuthUserId() == null) {
            log.warn("Tenant user {} has no login to update", tenantUser.getId());
            return;
        }
        log.info("Setting login of {} to {}", tenantUser.getEmail(), status);
        userAccountApi.setUserStatus(new SetUserStatusRequest(tenantUser.getAuthUserId(), status.name()));
    }
}

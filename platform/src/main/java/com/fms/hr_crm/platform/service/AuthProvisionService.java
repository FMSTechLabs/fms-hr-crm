package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.auth.InviteUserRequest;
import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.common.model.UserRole;
import com.fms.hr_crm.platform.model.dto.TenantAdminRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Encapsulates all user-provisioning calls to the auth module (through {@link UserAccountApi}). Tenant admins are
 * invited: auth emails them a single-use link to choose their own password. No password passes through here.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthProvisionService {

    private static final String TENANT = "TENANT";

    private final UserAccountApi userAccountApi;

    /**
     * Invites the first user of a tenant being provisioned, as its TENANT_OWNER.
     *
     * @return the new auth user id
     */
    public UUID inviteFirstAdmin(UUID tenantId, String email, String firstName, String lastName, String createdBy) {
        log.info("Inviting first owner {} of tenant {}", email, tenantId);
        var response = userAccountApi.inviteFirstOwner(tenantId, email, firstName, lastName,
                createdBy == null ? "platform" : createdBy);
        return response != null ? response.userId() : null;
    }

    /**
     * Invites an additional TENANT_ADMIN to an existing tenant.
     *
     * @return the new auth user id
     */
    public UUID inviteTenantAdmin(UUID tenantId, TenantAdminRequest request) {
        log.info("Inviting admin {} to tenant {}", request.email(), tenantId);
        return invite(tenantId, request.email(), request.firstName(), request.lastName(), UserRole.TENANT_ADMIN);
    }

    private UUID invite(UUID tenantId, String email, String firstName, String lastName, UserRole role) {
        var response = userAccountApi.inviteUser(new InviteUserRequest(
                email, firstName, lastName, role.name(), TENANT, tenantId));
        return response != null ? response.userId() : null;
    }
}

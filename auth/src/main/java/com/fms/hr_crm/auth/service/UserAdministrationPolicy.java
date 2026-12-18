package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.model.UserRole;
import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.common.security.RolePermissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Who may create and manage whom. A PLATFORM_ADMIN may create and manage any user; a TENANT_ADMIN only tenant users
 * of their own tenant, and never platform staff. Enforced here, on the backend, whatever the web app shows.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UserAdministrationPolicy {

    private final UserRepository userRepository;

    /** Throws {@link AccessDeniedException} unless the caller may create a user of this type and role in the tenant. */
    public void assertMayCreate(String callerEmail, UserType userType, UserRole role, UUID tenantId) {
        var caller = caller(callerEmail);
        if (RolePermissions.of(caller.getRole()).contains(Permission.PLATFORM_USERS_MANAGE)) {
            return;
        }
        boolean tenantAdminInOwnTenant = RolePermissions.of(caller.getRole()).contains(Permission.USERS_CREATE)
                && userType == UserType.TENANT
                && role != null && UserRole.TENANT_ROLES.contains(role)
                && (role != UserRole.TENANT_OWNER || caller.getRole() == UserRole.TENANT_OWNER)
                && caller.getTenantId() != null
                && caller.getTenantId().equals(tenantId);
        if (!tenantAdminInOwnTenant) {
            log.warn("User creation refused: {} ({}) tried to create {} / {} in tenant {}",
                    callerEmail, caller.getRole(), userType, role, tenantId);
            throw new AccessDeniedException("You may only create users in your own tenant");
        }
    }

    /** Throws {@link AccessDeniedException} unless the caller may manage this user (never their own account). */
    public void assertMayManage(String callerEmail, User target) {
        var caller = caller(callerEmail);
        if (caller.getId() != null && caller.getId().equals(target.getId())) {
            throw new AccessDeniedException("You can't change the status of your own account");
        }
        if (RolePermissions.of(caller.getRole()).contains(Permission.PLATFORM_USERS_MANAGE)) {
            return;
        }
        // only an owner may change an owner
        boolean tenantAdminInOwnTenant = RolePermissions.of(caller.getRole()).contains(Permission.USERS_UPDATE)
                && (target.getRole() != UserRole.TENANT_OWNER || caller.getRole() == UserRole.TENANT_OWNER)
                && target.getUserType() == UserType.TENANT
                && caller.getTenantId() != null
                && caller.getTenantId().equals(target.getTenantId());
        if (!tenantAdminInOwnTenant) {
            log.warn("User change refused: {} ({}) tried to change {}", callerEmail, caller.getRole(), target.getEmail());
            throw new AccessDeniedException("You may only manage users in your own tenant");
        }
    }

    /** Only an owner (or the platform) may give the owner role. */
    public void assertMayAssign(String callerEmail, UserRole role) {
        var caller = caller(callerEmail);
        if (role == UserRole.TENANT_OWNER && caller.getRole() != UserRole.TENANT_OWNER
                && !RolePermissions.of(caller.getRole()).contains(Permission.PLATFORM_USERS_MANAGE)) {
            throw new AccessDeniedException("Only an owner can make someone an owner");
        }
    }

    private User caller(String callerEmail) {
        if (callerEmail == null) {
            throw new AccessDeniedException("Unknown caller");
        }
        return userRepository.findByNormalizedEmail(User.normalizeEmail(callerEmail))
                .orElseThrow(() -> new AccessDeniedException("Unknown caller"));
    }
}

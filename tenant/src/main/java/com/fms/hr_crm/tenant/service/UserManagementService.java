package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.tenant.model.dto.request.CreateUserRequest;
import com.fms.hr_crm.tenant.model.dto.request.UpdateUserRequest;
import com.fms.hr_crm.tenant.model.dto.response.UserResponse;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.CustomRoleRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.TenantAccessResolver;
import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserManagementService {

    private final TenantUserRepository userRepository;
    private final AuthProvisionService authProvisionService;
    private final LicenseGuard licenseGuard;
    private final CustomRoleRepository customRoleRepository;
    private final TenantAccessResolver accessResolver;
    private final TenantAuditRecorder audit;

    public List<UserResponse> listUsers(UUID tenantId) {
        log.info("Listing users for tenant {}", tenantId);
        return userRepository.findAllByTenantIdAndStatusNot(tenantId, UserStatus.DELETED).stream()
                .map(UserResponse::from)
                .toList();
    }

    public UserResponse getUser(UUID tenantId, UUID userId) {
        var user = findOrThrow(tenantId, userId);
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse createUser(UUID tenantId, CreateUserRequest request) {
        log.info("Creating user {} for tenant {}", request.email(), tenantId);
        if (userRepository.existsByEmailAndTenantId(request.email(), tenantId)) {
            throw new IllegalStateException("A user with this email already exists in this tenant");
        }
        licenseGuard.assertCanAdd(tenantId, request.role());
        var user = TenantUser.builder()
                .tenantId(tenantId)
                .firstName(request.firstName())
                .lastName(request.lastName())
                .email(request.email())
                .role(request.role())
                .teamId(request.teamId())
                .status(UserStatus.INVITED)
                .build();
        var saved = userRepository.save(user);
        saved.setAuthUserId(authProvisionService.inviteTenantUser(tenantId, saved));
        audit.record(tenantId, "USER_INVITED", request.email() + " invited as " + request.role());
        return UserResponse.from(userRepository.save(saved));
    }

    /**
     * Creates the tenant profile for a user whose login already exists in auth-service
     * (e.g. the first admin provisioned by platform-service). Does nothing if it already exists.
     */
    @Transactional
    public void provisionExistingUser(ProvisionTenantUserRequest request) {
        if (request.authUserId() != null
                && userRepository.existsByAuthUserIdAndTenantId(request.authUserId(), request.tenantId())) {
            log.debug("Tenant profile already exists for auth user {}", request.authUserId());
            return;
        }
        if (userRepository.existsByEmailAndTenantId(request.email(), request.tenantId())) {
            log.debug("Tenant profile already exists for {}", request.email());
            return;
        }
        var user = TenantUser.builder()
                .tenantId(request.tenantId())
                .authUserId(request.authUserId())
                .firstName(request.firstName())
                .lastName(request.lastName())
                .email(request.email())
                .role(TenantUserRole.valueOf(request.role()))
                .status(request.invited() ? UserStatus.INVITED : UserStatus.ACTIVE)
                .build();
        userRepository.save(user);
        log.info("Tenant profile created for {} ({}) in tenant {}", request.email(), request.role(), request.tenantId());
    }

    @Transactional
    public UserResponse updateUser(UUID tenantId, UUID userId, UpdateUserRequest request) {
        log.info("Updating user {} for tenant {}", userId, tenantId);
        var user = findOrThrow(tenantId, userId);
        boolean roleChanges = request.role() != null && request.role() != user.getRole();
        boolean statusOff = request.status() != null && request.status() != UserStatus.ACTIVE;
        if (roleChanges || statusOff) {
            assertKeepsAnOwnerAndAdmin(user, roleChanges ? request.role() : user.getRole(), statusOff);
        }
        if (request.firstName() != null) user.setFirstName(request.firstName());
        if (request.lastName() != null) user.setLastName(request.lastName());
        if (roleChanges) {
            if (user.getStatus() == UserStatus.INVITED) {
                throw new IllegalStateException(
                        "This user has not accepted their invitation yet: revoke it and invite them with the new role");
            }
            licenseGuard.assertCanChange(tenantId, user.getRole(), request.role());
            authProvisionService.syncLoginRole(user, request.role());
            audit.record(tenantId, "USER_ROLE_CHANGED", user.getEmail() + ": " + user.getRole() + " → " + request.role());
            user.setRole(request.role());
            user.setCustomRoleId(null);      // a custom role belongs to one base role
        }
        if (request.status() != null && request.status() != user.getStatus()) {
            if (user.getStatus() == UserStatus.INVITED || request.status() == UserStatus.INVITED) {
                throw new IllegalStateException(
                        "This user has not accepted their invitation yet: resend or revoke the invitation instead");
            }
            if (request.status() == UserStatus.DELETED) {
                throw new IllegalArgumentException("Use delete to remove a user");
            }
            authProvisionService.syncLoginStatus(user, request.status());
            audit.record(tenantId, "USER_STATUS_CHANGED", user.getEmail() + ": " + user.getStatus() + " → " + request.status());
            user.setStatus(request.status());
        }
        if (request.teamId() != null) user.setTeamId(request.teamId());
        var saved = userRepository.save(user);
        accessResolver.evictTenant(tenantId);
        return UserResponse.from(saved);
    }

    @Transactional
    public void deleteUser(UUID tenantId, UUID userId) {
        log.info("Deleting user {} for tenant {}", userId, tenantId);
        var user = findOrThrow(tenantId, userId);
        if (user.getStatus() == UserStatus.INVITED) {
            revokeInvitation(tenantId, userId);
            return;
        }
        assertKeepsAnOwnerAndAdmin(user, user.getRole(), true);
        // Delete the login first: if that fails, the profile stays and nothing is half done.
        authProvisionService.deleteLogin(user);
        audit.record(tenantId, "USER_DELETED", user.getEmail() + " removed");
        // Soft delete: records that point to this profile (leads, calls, notes) keep their link
        user.setStatus(UserStatus.DELETED);
        user.setEmail("deleted-" + user.getId() + "@deleted.invalid");
        user.setFirstName("Deleted");
        user.setLastName("user");
        user.setTeamId(null);
        userRepository.save(user);
        accessResolver.evictTenant(tenantId);
        log.info("User {} deleted from tenant {}", userId, tenantId);
    }

    /**
     * Gives a user a custom role (or none, with {@code null}). The custom role must narrow the user's own role.
     */
    @Transactional
    public UserResponse setCustomRole(UUID tenantId, UUID userId, UUID customRoleId) {
        var user = findOrThrow(tenantId, userId);
        if (customRoleId != null) {
            var customRole = customRoleRepository.findByIdAndTenantId(customRoleId, tenantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Role", customRoleId));
            if (customRole.getBaseRole() != user.getRole()) {
                throw new IllegalArgumentException("The role '" + customRole.getName() + "' is for "
                        + customRole.getBaseRole() + " users; this user is " + user.getRole());
            }
        }
        user.setCustomRoleId(customRoleId);
        var saved = userRepository.save(user);
        audit.record(tenantId, "USER_CUSTOM_ROLE_CHANGED", user.getEmail() + (customRoleId == null
                ? ": custom role removed" : ": custom role set"));
        accessResolver.evictTenant(tenantId);
        log.info("Custom role of user {} in tenant {} set to {}", userId, tenantId, customRoleId);
        return UserResponse.from(saved);
    }

    /**
     * A tenant always keeps an active owner (when it has one) and at least one active owner or admin: they can't be
     * deleted, blocked or demoted while they are the last one.
     */
    private void assertKeepsAnOwnerAndAdmin(TenantUser user, TenantUserRole newRole, boolean leaves) {
        if (user.getStatus() != UserStatus.ACTIVE) {
            return;
        }
        var tenantId = user.getTenantId();
        boolean losesOwner = user.getRole() == TenantUserRole.OWNER && (leaves || newRole != TenantUserRole.OWNER);
        if (losesOwner && userRepository.countByTenantIdAndRoleAndStatus(tenantId, TenantUserRole.OWNER,
                UserStatus.ACTIVE) <= 1) {
            throw new IllegalStateException("This is the only owner of the organisation. "
                    + "Make someone else an owner first.");
        }
        boolean losesManagement = user.getRole().managesOrganisation() && (leaves || !newRole.managesOrganisation());
        if (losesManagement && userRepository.countByTenantIdAndRoleInAndStatus(tenantId, MANAGING_ROLES,
                UserStatus.ACTIVE) <= 1) {
            throw new IllegalStateException("This is the only active admin of the organisation. "
                    + "Make someone else an admin first.");
        }
    }

    private static final java.util.Set<TenantUserRole> MANAGING_ROLES =
            java.util.EnumSet.of(TenantUserRole.OWNER, TenantUserRole.ADMIN);

    public List<UserResponse> listAgents(UUID tenantId) {
        return userRepository.findAllByTenantIdAndRoleAndStatusNot(tenantId, TenantUserRole.AGENT, UserStatus.DELETED).stream()
                .map(UserResponse::from)
                .toList();
    }

    /** Sends a new invitation link to a user who has not accepted yet. */
    @Transactional
    public void resendInvitation(UUID tenantId, UUID userId) {
        authProvisionService.resendInvitation(invitedOrThrow(tenantId, userId));
        log.info("Invitation of user {} in tenant {} resent", userId, tenantId);
    }

    /** Withdraws the invitation of a user who has not accepted yet, and removes them. */
    @Transactional
    public void revokeInvitation(UUID tenantId, UUID userId) {
        var user = invitedOrThrow(tenantId, userId);
        audit.record(tenantId, "INVITATION_REVOKED", "Invitation of " + user.getEmail() + " revoked");
        // Remove the login first: if that fails, the profile stays and nothing is half done.
        authProvisionService.revokeInvitation(user);
        userRepository.delete(user);
        log.info("Invitation of user {} in tenant {} revoked", userId, tenantId);
    }

    /** Marks the profile of a user who accepted their invitation as ACTIVE. Does nothing if there is none. */
    @Transactional
    public void activateInvitedUser(UUID tenantId, UUID authUserId) {
        userRepository.findByAuthUserIdAndTenantId(authUserId, tenantId)
                .filter(user -> user.getStatus() == UserStatus.INVITED)
                .ifPresentOrElse(user -> {
                    user.setStatus(UserStatus.ACTIVE);
                    userRepository.save(user);
                    log.info("User {} accepted their invitation to tenant {}", user.getEmail(), tenantId);
                }, () -> log.warn("No invited profile for auth user {} in tenant {}", authUserId, tenantId));
    }

    private TenantUser invitedOrThrow(UUID tenantId, UUID userId) {
        var user = findOrThrow(tenantId, userId);
        if (user.getStatus() != UserStatus.INVITED) {
            throw new IllegalStateException(user.getEmail() + " has already accepted their invitation");
        }
        return user;
    }

    private TenantUser findOrThrow(UUID tenantId, UUID userId) {
        return userRepository.findByIdAndTenantId(userId, tenantId)
                .filter(found -> found.getStatus() != UserStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }
}

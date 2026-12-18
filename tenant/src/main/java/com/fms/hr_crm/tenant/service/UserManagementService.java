package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.tenant.model.dto.request.CreateUserRequest;
import com.fms.hr_crm.tenant.model.dto.request.UpdateUserRequest;
import com.fms.hr_crm.tenant.model.dto.response.UserResponse;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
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
        boolean losesAdmin = (request.role() != null && request.role() != TenantUserRole.ADMIN)
                || (request.status() != null && request.status() != UserStatus.ACTIVE);
        if (losesAdmin) {
            assertNotLastAdmin(user);
        }
        if (request.firstName() != null) user.setFirstName(request.firstName());
        if (request.lastName() != null) user.setLastName(request.lastName());
        if (request.role() != null) user.setRole(request.role());
        if (request.status() != null && request.status() != user.getStatus()) {
            if (user.getStatus() == UserStatus.INVITED || request.status() == UserStatus.INVITED) {
                throw new IllegalStateException(
                        "This user has not accepted their invitation yet: resend or revoke the invitation instead");
            }
            if (request.status() == UserStatus.DELETED) {
                throw new IllegalArgumentException("Use delete to remove a user");
            }
            authProvisionService.syncLoginStatus(user, request.status());
            user.setStatus(request.status());
        }
        if (request.teamId() != null) user.setTeamId(request.teamId());
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public void deleteUser(UUID tenantId, UUID userId) {
        log.info("Deleting user {} for tenant {}", userId, tenantId);
        var user = findOrThrow(tenantId, userId);
        if (user.getStatus() == UserStatus.INVITED) {
            revokeInvitation(tenantId, userId);
            return;
        }
        assertNotLastAdmin(user);
        // Delete the login first: if that fails, the profile stays and nothing is half done.
        authProvisionService.deleteLogin(user);
        // Soft delete: records that point to this profile (leads, calls, notes) keep their link
        user.setStatus(UserStatus.DELETED);
        user.setEmail("deleted-" + user.getId() + "@deleted.invalid");
        user.setFirstName("Deleted");
        user.setLastName("user");
        user.setTeamId(null);
        userRepository.save(user);
        log.info("User {} deleted from tenant {}", userId, tenantId);
    }

    /** A tenant always keeps at least one active admin who can manage it. */
    private void assertNotLastAdmin(TenantUser user) {
        if (user.getRole() == TenantUserRole.ADMIN && user.getStatus() == UserStatus.ACTIVE
                && userRepository.countByTenantIdAndRoleAndStatus(user.getTenantId(), TenantUserRole.ADMIN,
                        UserStatus.ACTIVE) <= 1) {
            throw new IllegalStateException("This is the only active admin of the organisation. "
                    + "Make someone else an admin first.");
        }
    }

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

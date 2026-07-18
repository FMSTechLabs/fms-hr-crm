package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.model.dto.request.CreateUserRequest;
import com.fms.hr_crm.tenant.model.dto.request.UpdateUserRequest;
import com.fms.hr_crm.tenant.model.dto.response.UserResponse;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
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

    public List<UserResponse> listUsers(UUID tenantId) {
        log.info("Listing users for tenant {}", tenantId);
        return userRepository.findAllByTenantId(tenantId).stream()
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
            throw new IllegalArgumentException("User with email already exists in this tenant");
        }
        var user = TenantUser.builder()
                .tenantId(tenantId)
                .firstName(request.firstName())
                .lastName(request.lastName())
                .email(request.email())
                .role(request.role())
                .teamId(request.teamId())
                .build();
        var saved = userRepository.save(user);
        authProvisionService.createTenantUser(tenantId, saved, request.password());
        return UserResponse.from(saved);
    }

    @Transactional
    public UserResponse updateUser(UUID tenantId, UUID userId, UpdateUserRequest request) {
        log.info("Updating user {} for tenant {}", userId, tenantId);
        var user = findOrThrow(tenantId, userId);
        if (request.firstName() != null) user.setFirstName(request.firstName());
        if (request.lastName() != null) user.setLastName(request.lastName());
        if (request.role() != null) user.setRole(request.role());
        if (request.status() != null) user.setStatus(request.status());
        if (request.teamId() != null) user.setTeamId(request.teamId());
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public void deleteUser(UUID tenantId, UUID userId) {
        log.info("Deleting user {} for tenant {}", userId, tenantId);
        var user = findOrThrow(tenantId, userId);
        userRepository.delete(user);
    }

    public List<UserResponse> listAgents(UUID tenantId) {
        return userRepository.findAllByTenantIdAndRole(tenantId, TenantUserRole.AGENT).stream()
                .map(UserResponse::from)
                .toList();
    }

    private TenantUser findOrThrow(UUID tenantId, UUID userId) {
        return userRepository.findByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
    }
}

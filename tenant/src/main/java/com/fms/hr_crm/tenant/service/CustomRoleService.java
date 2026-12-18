package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.common.security.RolePermissions;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.mapper.RoleMapper;
import com.fms.hr_crm.tenant.model.dto.request.CustomRoleRequest;
import com.fms.hr_crm.tenant.model.dto.response.CustomRoleResponse;
import com.fms.hr_crm.tenant.model.dto.response.RoleCatalogueResponse;
import com.fms.hr_crm.tenant.model.entity.CustomRole;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.repository.CustomRoleRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.TenantAccessResolver;
import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/** A tenant's custom roles. Each narrows a built-in role and can never give more than it. */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomRoleService {

    private final CustomRoleRepository repository;
    private final TenantUserRepository users;
    private final RoleMapper roleMapper;
    private final TenantAccessResolver accessResolver;
    private final TenantAuditRecorder audit;
    private final com.fms.hr_crm.tenant.billing.PlanGuard planGuard;

    public RoleCatalogueResponse catalogue() {
        var permissions = Arrays.stream(Permission.values()).filter(Permission::isTenantPermission).toList();
        var roles = Arrays.stream(TenantUserRole.values())
                .map(role -> new RoleCatalogueResponse.BuiltInRole(role, roleMapper.toUserRole(role).name(),
                        new TreeSet<>(RolePermissions.of(roleMapper.toUserRole(role))), DataScope.defaultFor(role)))
                .toList();
        return new RoleCatalogueResponse(permissions, roles);
    }

    public List<CustomRoleResponse> list(UUID tenantId) {
        return repository.findAllByTenantIdOrderByName(tenantId).stream().map(CustomRoleResponse::from).toList();
    }

    @Transactional
    public CustomRoleResponse create(UUID tenantId, CustomRoleRequest request) {
        planGuard.requireFeature(tenantId, com.fms.hr_crm.tenant.billing.PlanGuard.CUSTOM_ROLES, "Custom roles");
        if (repository.existsByTenantIdAndNameIgnoreCase(tenantId, request.name().trim())) {
            throw new IllegalStateException("A role named '" + request.name().trim() + "' already exists");
        }
        var role = new CustomRole();
        role.setTenantId(tenantId);
        apply(role, request);
        var saved = repository.save(role);
        log.info("Custom role '{}' ({}) created in tenant {}", saved.getName(), saved.getBaseRole(), tenantId);
        audit.record(tenantId, "ROLE_CREATED", "Role '" + saved.getName() + "' created");
        return CustomRoleResponse.from(saved);
    }

    @Transactional
    public CustomRoleResponse update(UUID tenantId, UUID roleId, CustomRoleRequest request) {
        var role = findOrThrow(tenantId, roleId);
        if (!role.getName().equalsIgnoreCase(request.name().trim())
                && repository.existsByTenantIdAndNameIgnoreCase(tenantId, request.name().trim())) {
            throw new IllegalStateException("A role named '" + request.name().trim() + "' already exists");
        }
        if (request.baseRole() != role.getBaseRole() && users.existsByCustomRoleId(roleId)) {
            throw new IllegalStateException("People have this role: its base role can't change");
        }
        apply(role, request);
        var saved = repository.save(role);
        accessResolver.evictTenant(tenantId);
        log.info("Custom role '{}' updated in tenant {}", saved.getName(), tenantId);
        audit.record(tenantId, "ROLE_UPDATED", "Role '" + saved.getName() + "' updated");
        return CustomRoleResponse.from(saved);
    }

    @Transactional
    public void delete(UUID tenantId, UUID roleId) {
        var role = findOrThrow(tenantId, roleId);
        if (users.existsByCustomRoleId(roleId)) {
            throw new IllegalStateException("People have this role: give them another role first");
        }
        repository.delete(role);
        log.info("Custom role '{}' deleted from tenant {}", role.getName(), tenantId);
        audit.record(tenantId, "ROLE_DELETED", "Role '" + role.getName() + "' deleted");
    }

    /** Checks the request: only tenant permissions, all within the base role, scope no wider than the base role's. */
    private void apply(CustomRole role, CustomRoleRequest request) {
        if (request.baseRole() == TenantUserRole.OWNER) {
            throw new IllegalArgumentException("Owners always have every permission; base a role on another role");
        }
        var allowed = RolePermissions.of(roleMapper.toUserRole(request.baseRole()));
        var extra = EnumSet.noneOf(Permission.class);
        request.permissions().stream().filter(p -> !allowed.contains(p)).forEach(extra::add);
        if (!extra.isEmpty()) {
            throw new IllegalArgumentException("A role based on " + request.baseRole() + " can't have " + extra);
        }
        var baseScope = DataScope.defaultFor(request.baseRole());
        var scope = request.dataScope() != null ? request.dataScope() : baseScope;
        if (scope.ordinal() < baseScope.ordinal()) {
            throw new IllegalArgumentException("A role based on " + request.baseRole() + " can see at most "
                    + baseScope + " records");
        }
        role.setName(request.name().trim());
        role.setDescription(request.description());
        role.setBaseRole(request.baseRole());
        role.setDataScope(scope);
        role.setPermissions(request.permissions().isEmpty() ? EnumSet.noneOf(Permission.class)
                : EnumSet.copyOf(request.permissions()));
    }

    private CustomRole findOrThrow(UUID tenantId, UUID roleId) {
        return repository.findByIdAndTenantId(roleId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Role", roleId));
    }
}

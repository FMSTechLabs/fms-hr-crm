package com.fms.hr_crm.tenant.security;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.common.security.RolePermissions;
import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.tenant.mapper.RoleMapper;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.repository.CustomRoleRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.EnumSet;
import java.util.UUID;

/**
 * Works out a tenant user's {@link TenantAccess} from their role, their profile's team and custom role. Cached for
 * a short while per user; changes to roles and users evict the tenant's entries.
 */
@Service
@Slf4j
public class TenantAccessResolver {

    private final TenantUserRepository users;
    private final CustomRoleRepository customRoles;
    private final RoleMapper roleMapper;
    private final Cache<Key, TenantAccess> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(60))
            .maximumSize(50_000)
            .build();

    public TenantAccessResolver(TenantUserRepository users, CustomRoleRepository customRoles, RoleMapper roleMapper) {
        this.users = users;
        this.customRoles = customRoles;
        this.roleMapper = roleMapper;
    }

    /** Reads the tenant's own schema; the caller does not need to be inside the tenant context. */
    public TenantAccess resolve(UUID tenantId, UUID authUserId, String loginRole) {
        return cache.get(new Key(tenantId, authUserId, loginRole),
                key -> TenantContext.callAs(tenantId, () -> load(tenantId, authUserId, loginRole)));
    }

    /** Forgets cached access of everyone in the tenant (after a role or user change). */
    public void evictTenant(UUID tenantId) {
        cache.asMap().keySet().removeIf(key -> key.tenantId().equals(tenantId));
    }

    private TenantAccess load(UUID tenantId, UUID authUserId, String loginRole) {
        var role = roleMapper.fromUserRole(loginRole);
        var base = EnumSet.noneOf(Permission.class);
        base.addAll(RolePermissions.of(loginRole));
        if (role == null) {
            return new TenantAccess(base, DataScope.OWN, null, null);
        }
        var profile = users.findByAuthUserIdAndTenantId(authUserId, tenantId).orElse(null);
        var teamId = profile != null ? profile.getTeamId() : null;
        var customRole = profile != null && profile.getCustomRoleId() != null
                ? customRoles.findByIdAndTenantId(profile.getCustomRoleId(), tenantId)
                        .filter(custom -> custom.getBaseRole() == role).orElse(null)
                : null;
        if (customRole == null) {
            return new TenantAccess(base, DataScope.defaultFor(role), teamId, null);
        }
        var narrowed = EnumSet.copyOf(base);
        narrowed.retainAll(customRole.getPermissions());
        log.debug("User {} in tenant {} uses custom role {}", authUserId, tenantId, customRole.getName());
        return new TenantAccess(narrowed, narrowest(customRole.getDataScope(), DataScope.defaultFor(role)), teamId,
                customRole.getId());
    }

    /** A custom role may narrow the record scope but never widen it. */
    private static DataScope narrowest(DataScope a, DataScope b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }

    private record Key(UUID tenantId, UUID userId, String role) {}
}

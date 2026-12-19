package com.fms.hr_crm.tenant.security;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.mapper.RoleMapper;
import com.fms.hr_crm.tenant.model.entity.CustomRole;
import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.repository.CustomRoleRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TenantAccessResolverTest {

    private final TenantUserRepository users = mock(TenantUserRepository.class);
    private final CustomRoleRepository customRoles = mock(CustomRoleRepository.class);
    private final TenantAccessResolver resolver = new TenantAccessResolver(users, customRoles, new RoleMapper());
    private final UUID tenant = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Test
    void builtInRolesGetTheirDefaults() {
        var agent = resolver.resolve(tenant, userId, "SALES_AGENT");
        assertThat(agent.has(Permission.LEADS_CREATE)).isTrue();
        assertThat(agent.dataScope()).isEqualTo(DataScope.OWN);
        assertThat(resolver.resolve(tenant, userId, "TENANT_ADMIN").dataScope()).isEqualTo(DataScope.ALL);
    }

    @Test
    void aCustomRoleNarrowsAndIsCachedUntilEvicted() {
        var role = new CustomRole();
        role.setId(UUID.randomUUID());
        role.setName("Read-only agent");
        role.setBaseRole(TenantUserRole.AGENT);
        role.setDataScope(DataScope.OWN);
        role.setPermissions(EnumSet.of(Permission.LEADS_VIEW, Permission.USERS_DELETE));   // USERS_DELETE is dropped
        var profile = TenantUser.builder().tenantId(tenant).authUserId(userId).customRoleId(role.getId())
                .teamId(UUID.randomUUID()).role(TenantUserRole.AGENT).build();
        when(users.findByAuthUserIdAndTenantId(userId, tenant)).thenReturn(Optional.of(profile));
        when(customRoles.findByIdAndTenantId(role.getId(), tenant)).thenReturn(Optional.of(role));

        var access = resolver.resolve(tenant, userId, "SALES_AGENT");
        assertThat(access.permissions()).containsExactly(Permission.LEADS_VIEW);
        assertThat(access.customRoleId()).isEqualTo(role.getId());
        assertThat(access.teamId()).isEqualTo(profile.getTeamId());

        resolver.resolve(tenant, userId, "SALES_AGENT");
        verify(users, times(1)).findByAuthUserIdAndTenantId(userId, tenant);
        resolver.evictTenant(tenant);
        resolver.resolve(tenant, userId, "SALES_AGENT");
        verify(users, times(2)).findByAuthUserIdAndTenantId(userId, tenant);
    }

    @Test
    void aCustomRoleForAnotherBaseRoleIsIgnored() {
        var role = new CustomRole();
        role.setId(UUID.randomUUID());
        role.setBaseRole(TenantUserRole.VIEWER);
        role.setDataScope(DataScope.ALL);
        var profile = TenantUser.builder().tenantId(tenant).authUserId(userId).customRoleId(role.getId()).build();
        when(users.findByAuthUserIdAndTenantId(userId, tenant)).thenReturn(Optional.of(profile));
        when(customRoles.findByIdAndTenantId(role.getId(), tenant)).thenReturn(Optional.of(role));

        assertThat(resolver.resolve(tenant, userId, "SALES_AGENT").customRoleId()).isNull();
    }

    @Test
    void platformRolesGetNoTenantPermissions() {
        assertThat(resolver.resolve(tenant, userId, "PLATFORM_ADMIN").has(Permission.LEADS_VIEW)).isFalse();
    }
}

package com.fms.hr_crm.common.security;

import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RolePermissionsTest {

    @Test
    void everyRoleHasPermissionsAndTenantRolesGetNoPlatformOnes() {
        for (var role : UserRole.values()) {
            assertThat(RolePermissions.of(role)).as(role.name()).isNotEmpty();
            if (UserRole.TENANT_ROLES.contains(role)) {
                assertThat(RolePermissions.of(role)).as(role.name()).doesNotContainAnyElementsOf(Permission.PLATFORM);
            } else {
                assertThat(RolePermissions.of(role)).as(role.name()).isSubsetOf(Permission.PLATFORM);
            }
        }
    }

    @Test
    void rolesGetWhatTheirJobNeeds() {
        assertThat(RolePermissions.of(UserRole.TENANT_OWNER)).containsAll(Permission.TENANT);
        assertThat(RolePermissions.of(UserRole.TENANT_ADMIN)).contains(Permission.USERS_CREATE, Permission.ROLES_MANAGE)
                .doesNotContain(Permission.BILLING_MANAGE);
        assertThat(RolePermissions.of(UserRole.SALES_AGENT)).contains(Permission.LEADS_CREATE)
                .doesNotContain(Permission.USERS_VIEW, Permission.LEADS_DELETE, Permission.LEADS_ASSIGN);
        assertThat(RolePermissions.of(UserRole.SALES_MANAGER)).contains(Permission.LEADS_ASSIGN);
        assertThat(RolePermissions.of(UserRole.TENANT_VIEWER)).allMatch(p -> p.name().endsWith("_VIEW"));
        assertThat(RolePermissions.of(UserRole.PLATFORM_SUPPORT)).contains(Permission.SUPPORT_ACTIONS)
                .doesNotContain(Permission.TENANTS_MANAGE);
    }

    @Test
    void retiredRoleNamesStillWorkAndUnknownOnesGetNothing() {
        assertThat(RolePermissions.of("TENANT_AGENT")).isEqualTo(RolePermissions.of(UserRole.SALES_AGENT));
        assertThat(RolePermissions.of("PLATFORM_AGENT")).isEqualTo(RolePermissions.of(UserRole.PLATFORM_SUPPORT));
        assertThat(RolePermissions.of("NOPE")).isEmpty();
        assertThat(RolePermissions.of((String) null)).isEmpty();
    }

    @Test
    void authoritiesCarryTheRoleAndEachPermission() {
        var authorities = Authorities.forRole("TENANT_VIEWER");
        assertThat(authorities).extracting(Object::toString).contains("ROLE_TENANT_VIEWER", "LEADS_VIEW");
    }
}

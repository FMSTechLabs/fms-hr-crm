package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.mapper.RoleMapper;
import com.fms.hr_crm.tenant.model.dto.request.CustomRoleRequest;
import com.fms.hr_crm.tenant.model.entity.CustomRole;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.repository.CustomRoleRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.TenantAccessResolver;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CustomRoleServiceTest {

    private final CustomRoleRepository repository = mock(CustomRoleRepository.class);
    private final TenantUserRepository users = mock(TenantUserRepository.class);
    private final TenantAccessResolver resolver = mock(TenantAccessResolver.class);
    private final CustomRoleService service = new CustomRoleService(repository, users, new RoleMapper(), resolver,
            org.mockito.Mockito.mock(com.fms.hr_crm.tenant.account.TenantAuditRecorder.class),
            org.mockito.Mockito.mock(com.fms.hr_crm.tenant.billing.PlanGuard.class));
    private final UUID tenant = UUID.randomUUID();

    CustomRoleServiceTest() {
        when(repository.save(any(CustomRole.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void aCustomRoleNarrowsItsBaseRole() {
        var response = service.create(tenant, new CustomRoleRequest(" Junior agent ", null, TenantUserRole.AGENT,
                Set.of(Permission.LEADS_VIEW, Permission.LEADS_UPDATE), null));
        assertThat(response.name()).isEqualTo("Junior agent");
        assertThat(response.dataScope()).isEqualTo(DataScope.OWN);
        assertThat(response.permissions()).containsExactly(Permission.LEADS_VIEW, Permission.LEADS_UPDATE);
    }

    @Test
    void itCanNeverGiveMoreThanTheBaseRole() {
        assertThatThrownBy(() -> service.create(tenant, new CustomRoleRequest("Agent+", null, TenantUserRole.AGENT,
                Set.of(Permission.USERS_DELETE), null))).hasMessageContaining("USERS_DELETE");
        assertThatThrownBy(() -> service.create(tenant, new CustomRoleRequest("Wide agent", null, TenantUserRole.AGENT,
                Set.of(Permission.LEADS_VIEW), DataScope.ALL))).hasMessageContaining("at most OWN");
        assertThatThrownBy(() -> service.create(tenant, new CustomRoleRequest("Co-owner", null, TenantUserRole.OWNER,
                Set.of(), null))).isInstanceOf(IllegalArgumentException.class);
        when(repository.existsByTenantIdAndNameIgnoreCase(tenant, "Auditor")).thenReturn(true);
        assertThatThrownBy(() -> service.create(tenant, new CustomRoleRequest("Auditor", null, TenantUserRole.VIEWER,
                Set.of(), null))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aRoleInUseKeepsItsBaseRoleAndCannotBeDeleted() {
        var role = new CustomRole();
        role.setId(UUID.randomUUID());
        role.setTenantId(tenant);
        role.setName("Auditor");
        role.setBaseRole(TenantUserRole.VIEWER);
        when(repository.findByIdAndTenantId(role.getId(), tenant)).thenReturn(Optional.of(role));
        when(users.existsByCustomRoleId(role.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.update(tenant, role.getId(), new CustomRoleRequest("Auditor", null,
                TenantUserRole.AGENT, Set.of(), null))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.delete(tenant, role.getId())).isInstanceOf(IllegalStateException.class);

        service.update(tenant, role.getId(), new CustomRoleRequest("Auditor", "Reads deals", TenantUserRole.VIEWER,
                Set.of(Permission.DEALS_VIEW), null));
        assertThat(role.getPermissions()).containsExactly(Permission.DEALS_VIEW);
        verify(resolver).evictTenant(tenant);

        when(users.existsByCustomRoleId(role.getId())).thenReturn(false);
        service.delete(tenant, role.getId());
        verify(repository).delete(role);
    }

    @Test
    void theCatalogueListsTenantPermissionsAndBuiltInRoles() {
        var catalogue = service.catalogue();
        assertThat(catalogue.permissions()).contains(Permission.LEADS_VIEW).doesNotContain(Permission.TENANTS_MANAGE);
        assertThat(catalogue.roles()).hasSize(TenantUserRole.values().length);
        assertThat(service.list(tenant)).isEmpty();
    }
}

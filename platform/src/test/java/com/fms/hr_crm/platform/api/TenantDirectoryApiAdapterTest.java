package com.fms.hr_crm.platform.api;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TenantDirectoryApiAdapterTest {

    private final TenantHelper tenantHelper = mock(TenantHelper.class);
    private final TenantRepository repository = mock(TenantRepository.class);
    private final TenantDirectoryApiAdapter adapter = new TenantDirectoryApiAdapter(tenantHelper, repository);

    private Tenant tenant(UUID id) {
        var tenant = new Tenant();
        tenant.setId(id);
        tenant.setStatus(TenantStatus.SUSPENDED);
        tenant.setMaxRecruiters(5);
        return tenant;
    }

    @Test
    void listsAllTenantsAndOnlyActiveOrTrialForWork() {
        var all = List.of(UUID.randomUUID(), UUID.randomUUID());
        var active = List.of(all.get(0));
        when(repository.findAllIds()).thenReturn(all);
        when(repository.findIdsByStatusIn(List.of(TenantStatus.ACTIVE, TenantStatus.TRIAL))).thenReturn(active);

        assertThat(adapter.listTenantIds()).isEqualTo(all);
        assertThat(adapter.listActiveTenantIds()).isEqualTo(active);
    }

    @Test
    void returnsStatusAndLicence() {
        var id = UUID.randomUUID();
        when(tenantHelper.findOrThrow(id)).thenReturn(tenant(id));

        assertThat(adapter.getTenantStatus(id).isSuspended()).isTrue();
        var licence = adapter.getTenantLicense(id);
        assertThat(licence.maxRecruiters()).isEqualTo(5);
        assertThat(licence.maxViewers()).isNull();
    }

    @Test
    void unknownTenantThrows() {
        var id = UUID.randomUUID();
        when(tenantHelper.findOrThrow(id)).thenThrow(new IllegalArgumentException("Tenant not found"));

        assertThatThrownBy(() -> adapter.getTenantStatus(id)).isInstanceOf(IllegalArgumentException.class);
    }
}

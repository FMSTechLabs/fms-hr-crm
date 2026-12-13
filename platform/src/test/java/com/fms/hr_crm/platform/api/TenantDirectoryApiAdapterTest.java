package com.fms.hr_crm.platform.api;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.util.TenantHelper;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TenantDirectoryApiAdapterTest {

    private final TenantHelper tenantHelper = mock(TenantHelper.class);
    private final TenantDirectoryApiAdapter adapter = new TenantDirectoryApiAdapter(tenantHelper);

    private Tenant tenant(UUID id) {
        var tenant = new Tenant();
        tenant.setId(id);
        tenant.setStatus(TenantStatus.SUSPENDED);
        tenant.setMaxRecruiters(5);
        return tenant;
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

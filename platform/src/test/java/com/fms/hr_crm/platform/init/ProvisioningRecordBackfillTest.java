package com.fms.hr_crm.platform.init;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.TenantProvisioningService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

class ProvisioningRecordBackfillTest {

    private final TenantRepository tenants = mock(TenantRepository.class);
    private final TenantProvisioningService provisioning = mock(TenantProvisioningService.class);

    @Test
    void everyTenantIsVisitedAndOneFailureDoesNotStopTheOthers() {
        var a = tenant();
        var b = tenant();
        when(tenants.findAll()).thenReturn(List.of(a, b));
        when(provisioning.recordExisting(a.getId())).thenThrow(new IllegalStateException("db"));

        new ProvisioningRecordBackfill(tenants, provisioning).run(new DefaultApplicationArguments());

        verify(provisioning).recordExisting(b.getId());
    }

    private static Tenant tenant() {
        var t = new Tenant();
        t.setId(UUID.randomUUID());
        return t;
    }
}

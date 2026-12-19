package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.tenant.TenantSchemaApi;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.Mockito.*;

class TenantSchemaServiceTest {

    @Test
    void asksTheTenantModuleToProvisionTheSchema() {
        var api = mock(TenantSchemaApi.class);
        var tenantId = UUID.randomUUID();

        new TenantSchemaService(api).createSchema(tenantId);

        verify(api).provisionSchema(tenantId);
    }
}

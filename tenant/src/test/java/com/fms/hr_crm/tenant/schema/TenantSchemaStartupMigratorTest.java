package com.fms.hr_crm.tenant.schema;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.tenant.api.TenantSchemaApiAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

class TenantSchemaStartupMigratorTest {

    private final TenantDirectoryApi directory = mock(TenantDirectoryApi.class);
    private final TenantSchemaMigrator migrator = mock(TenantSchemaMigrator.class);

    @Test
    void everyTenantIsMigratedEvenIfOneFails() {
        var broken = UUID.randomUUID();
        var fine = UUID.randomUUID();
        when(directory.listTenantIds()).thenReturn(List.of(broken, fine));
        when(migrator.migrate(broken)).thenThrow(new IllegalStateException("bad changelog"));

        new TenantSchemaStartupMigrator(directory, migrator).run(new DefaultApplicationArguments());

        verify(migrator).migrate(broken);
        verify(migrator).migrate(fine);
    }

    @Test
    void theSchemaApiMigratesTheTenant() {
        var tenantId = UUID.randomUUID();
        new TenantSchemaApiAdapter(migrator).provisionSchema(tenantId);
        verify(migrator).migrate(tenantId);
    }

    @Test
    void nothingRunsWhenLiquibaseIsOff() {
        var off = new TenantSchemaMigrator(null, null, java.util.List.of(), false);
        org.assertj.core.api.Assertions.assertThat(off.migrate(UUID.fromString("0bed2096-71e3-4d52-9a9d-7a56763c5d44")))
                .isEqualTo("tenant_0bed209671e34d529a9d7a56763c5d44");
    }
}

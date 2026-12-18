package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.tenant.TenantSchemas;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TenantSchemaServiceTest {

    @Test
    void createsTheTenantsSchemaIfMissing() throws Exception {
        var dataSource = mock(DataSource.class);
        var connection = mock(Connection.class);
        var statement = mock(Statement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        var tenantId = UUID.randomUUID();

        var schema = new TenantSchemaService(dataSource).createSchema(tenantId);

        assertThat(schema).isEqualTo(TenantSchemas.forTenant(tenantId));
        verify(statement).execute("CREATE SCHEMA IF NOT EXISTS " + schema);
    }
}

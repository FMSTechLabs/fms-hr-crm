package com.fms.hr_crm.app.tenancy;

import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class SchemaPerTenantConnectionProviderTest {

    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final DatabaseMetaData metaData = mock(DatabaseMetaData.class);
    private SchemaPerTenantConnectionProvider provider;

    @BeforeEach
    void setUp() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(mock(Statement.class));
        when(connection.getMetaData()).thenReturn(metaData);
        provider = new SchemaPerTenantConnectionProvider(dataSource, "tenant");
    }

    @Test
    void onDatabasesThatUpperCaseNamesTheStoredNameIsUsed() throws Exception {
        when(metaData.storesUpperCaseIdentifiers()).thenReturn(true);
        var h2Provider = new SchemaPerTenantConnectionProvider(dataSource, "tenant");
        var schema = TenantSchemas.forTenant(UUID.randomUUID());

        h2Provider.getConnection(schema);
        h2Provider.releaseConnection(schema, connection);

        verify(connection).setSchema(schema.toUpperCase());
        verify(connection).setSchema("NO_TENANT");
    }

    @Test
    void createsTheEmptyFallbackSchemaAtStartup() throws Exception {
        verify(connection.createStatement()).execute("CREATE SCHEMA IF NOT EXISTS no_tenant");
    }

    @Test
    void borrowPointsAtTheTenantAndReleasePointsBackAtTheEmptySchema() throws Exception {
        var schema = TenantSchemas.forTenant(UUID.randomUUID());

        assertThat(provider.getConnection(schema)).isSameAs(connection);
        provider.releaseConnection(schema, connection);

        InOrder order = inOrder(connection);
        order.verify(connection).setSchema(schema);
        order.verify(connection).setSchema(TenantSchemas.NONE);
        order.verify(connection).close();
    }

    @Test
    void aMalformedSchemaIsRefusedAndTheConnectionReturned() throws Exception {
        assertThatThrownBy(() -> provider.getConnection("public; drop table x"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(connection, never()).setSchema(anyString());
        verify(connection, atLeastOnce()).close();
    }

    @Test
    void theConnectionIsReturnedEvenIfResettingFails() throws Exception {
        doThrow(new SQLException("gone")).when(connection).setSchema(TenantSchemas.NONE);
        assertThatThrownBy(() -> provider.releaseConnection("x", connection)).isInstanceOf(SQLException.class);
        verify(connection, atLeastOnce()).close();
    }

    @Test
    void anyConnectionPointsAtTheReferenceSchemaAndIsResetOnRelease() throws Exception {
        assertThat(provider.getAnyConnection()).isSameAs(connection);
        provider.releaseAnyConnection(connection);
        InOrder order = inOrder(connection);
        order.verify(connection).setSchema("tenant");
        order.verify(connection).setSchema(TenantSchemas.NONE);
        order.verify(connection).close();
        assertThat(provider.supportsAggressiveRelease()).isFalse();
        assertThat(provider.unwrap(SchemaPerTenantConnectionProvider.class)).isSameAs(provider);
        assertThatThrownBy(() -> provider.unwrap(String.class)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resolverFollowsTheTenantContext() {
        var resolver = new CurrentTenantSchemaResolver();
        var tenantId = UUID.randomUUID();
        assertThat(resolver.resolveCurrentTenantIdentifier()).isEqualTo(TenantSchemas.NONE);
        assertThat(TenantContext.callAs(tenantId, resolver::resolveCurrentTenantIdentifier))
                .isEqualTo(TenantSchemas.forTenant(tenantId));
        assertThat(resolver.isRoot("x")).isFalse();
        assertThat(resolver.validateExistingCurrentSessions()).isTrue();
    }
}

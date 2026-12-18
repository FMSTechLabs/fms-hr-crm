package com.fms.hr_crm.app.tenancy;

import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.engine.jdbc.connections.spi.MultiTenantConnectionProvider;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

/**
 * Hibernate schema multi-tenancy over the one shared connection pool. A borrowed connection is pointed at the
 * tenant's schema; on release it is pointed back at the empty {@link TenantSchemas#NONE} schema before it returns to
 * the pool, so no connection can carry one tenant's schema into another tenant's work. Module entities that name their
 * schema ({@code auth}, {@code platform}, …) are unaffected; tenant entities without a schema follow the tenant.
 */
@Slf4j
public class SchemaPerTenantConnectionProvider implements MultiTenantConnectionProvider<String> {

    private final transient DataSource dataSource;
    /** True on databases that fold unquoted names to upper case (H2); schemas are created unquoted. */
    private final boolean upperCaseNames;

    public SchemaPerTenantConnectionProvider(DataSource dataSource) {
        this.dataSource = dataSource;
        SchemaAwareLiquibaseFactory.ensureSchemaExists(dataSource, TenantSchemas.NONE);
        try (var connection = dataSource.getConnection()) {
            this.upperCaseNames = connection.getMetaData().storesUpperCaseIdentifiers();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read database metadata", e);
        }
    }

    /** The name as the database stored it, since {@link Connection#setSchema} matches it exactly. */
    private String stored(String schema) {
        return upperCaseNames ? schema.toUpperCase(Locale.ROOT) : schema;
    }

    @Override
    public Connection getAnyConnection() throws SQLException {
        return dataSource.getConnection();
    }

    @Override
    public void releaseAnyConnection(Connection connection) throws SQLException {
        connection.close();
    }

    @Override
    public Connection getConnection(String schema) throws SQLException {
        var connection = getAnyConnection();
        try {
            connection.setSchema(stored(TenantSchemas.requireValid(schema)));
        } catch (SQLException | RuntimeException e) {
            connection.close();
            throw e;
        }
        log.trace("Connection pointed at schema {}", schema);
        return connection;
    }

    @Override
    public void releaseConnection(String schema, Connection connection) throws SQLException {
        try {
            connection.setSchema(stored(TenantSchemas.NONE));
        } finally {
            connection.close();
        }
    }

    @Override
    public boolean supportsAggressiveRelease() {
        return false;
    }

    @Override
    public boolean isUnwrappableAs(Class<?> unwrapType) {
        return unwrapType.isInstance(this);
    }

    @Override
    public <T> T unwrap(Class<T> unwrapType) {
        if (isUnwrappableAs(unwrapType)) {
            return unwrapType.cast(this);
        }
        throw new IllegalArgumentException("Cannot unwrap to " + unwrapType);
    }
}

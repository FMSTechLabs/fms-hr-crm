package com.fms.hr_crm.common.db;

import liquibase.integration.spring.SpringLiquibase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Builds the {@link SpringLiquibase} bean each module registers for its own schema.
 * <p>
 * The schema is created if missing and both the module's tables and Liquibase's own changelog
 * tables live in it, so modules sharing one database never see each other's tables.
 * With no schema the connection's default schema is used.
 */
@Slf4j
public final class SchemaAwareLiquibaseFactory {

    private static final Pattern SAFE_SCHEMA = Pattern.compile("[a-z_][a-z0-9_]{0,62}");

    private SchemaAwareLiquibaseFactory() {
    }

    public static SpringLiquibase create(DataSource dataSource, String changeLog, boolean enabled, String schema) {
        var liquibase = new SpringLiquibase();
        liquibase.setDataSource(dataSource);
        liquibase.setChangeLog(changeLog);
        liquibase.setShouldRun(enabled);

        if (StringUtils.hasText(schema)) {
            if (enabled) {
                ensureSchemaExists(dataSource, schema);
            }
            liquibase.setDefaultSchema(schema);
            liquibase.setLiquibaseSchema(schema);
            // lets raw <sql> blocks write ${schema}.table_name
            liquibase.setChangeLogParameters(Map.of("schema", schema));
        }
        log.info("Liquibase configured: changeLog={}, enabled={}, schema={}",
                changeLog, enabled, StringUtils.hasText(schema) ? schema : "(default)");
        return liquibase;
    }

    /**
     * Liquibase cannot create the schema its own tracking tables live in, so do it first.
     * The name is checked against a strict pattern because DDL cannot take bind parameters.
     */
    public static void ensureSchemaExists(DataSource dataSource, String schema) {
        if (!SAFE_SCHEMA.matcher(schema).matches()) {
            throw new IllegalArgumentException("Invalid schema name: " + schema);
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS " + schema);
            log.info("Schema {} is ready", schema);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create schema " + schema, e);
        }
    }
}

package com.fms.hr_crm.common.db;

import liquibase.integration.spring.SpringLiquibase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Pattern;

/**
 * Builds the {@link SpringLiquibase} bean every service registers by hand.
 * <p>
 * When a schema is given (Postgres / Neon profiles), the schema is created if missing and both
 * the service's tables and Liquibase's own changelog tables live in it, so services sharing one
 * database never see each other's tables. With no schema (H2 profiles) the default schema is used.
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
        }
        log.info("Liquibase configured: changeLog={}, enabled={}, schema={}",
                changeLog, enabled, StringUtils.hasText(schema) ? schema : "(default)");
        return liquibase;
    }

    /**
     * Liquibase cannot create the schema its own tracking tables live in, so do it first.
     * The name is checked against a strict pattern because DDL cannot take bind parameters.
     */
    static void ensureSchemaExists(DataSource dataSource, String schema) {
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

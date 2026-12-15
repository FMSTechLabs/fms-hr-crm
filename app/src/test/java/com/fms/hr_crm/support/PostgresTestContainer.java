package com.fms.hr_crm.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * A real PostgreSQL 16 (the version Neon runs) for integration tests, started once per test JVM and shared by
 * every test class that imports this configuration. Spring Boot wires the datasource to it.
 * <p>
 * Use with {@code @Import(PostgresTestContainer.class)} and {@code @ActiveProfiles("pgtest")}. Needs Docker.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestContainer {

    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("hrcrm").withReuse(false);

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return POSTGRES;
    }
}

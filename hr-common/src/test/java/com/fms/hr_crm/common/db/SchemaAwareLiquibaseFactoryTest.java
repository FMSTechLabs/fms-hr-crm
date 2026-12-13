package com.fms.hr_crm.common.db;

import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class SchemaAwareLiquibaseFactoryTest {

    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final Statement statement = mock(Statement.class);

    private void stubConnection() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
    }

    @Test
    void withSchemaCreatesItAndPointsLiquibaseAtIt() throws Exception {
        stubConnection();
        var liquibase = SchemaAwareLiquibaseFactory.create(dataSource, "classpath:x.xml", true, "auth_svc");

        verify(statement).execute("CREATE SCHEMA IF NOT EXISTS auth_svc");
        assertThat(liquibase.getDefaultSchema()).isEqualTo("auth_svc");
        assertThat(liquibase.getLiquibaseSchema()).isEqualTo("auth_svc");
        assertThat(liquibase.getChangeLog()).isEqualTo("classpath:x.xml");
    }

    @Test
    void withoutSchemaUsesDefaultAndTouchesNoConnection() throws Exception {
        var liquibase = SchemaAwareLiquibaseFactory.create(dataSource, "classpath:x.xml", true, "");

        verify(dataSource, never()).getConnection();
        assertThat(liquibase.getDefaultSchema()).isNull();
    }

    @Test
    void disabledLiquibaseDoesNotCreateSchema() throws Exception {
        SchemaAwareLiquibaseFactory.create(dataSource, "classpath:x.xml", false, "auth_svc");
        verify(dataSource, never()).getConnection();
    }

    @Test
    void rejectsUnsafeSchemaNames() {
        assertThatThrownBy(() -> SchemaAwareLiquibaseFactory.ensureSchemaExists(dataSource, "x; DROP TABLE users"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

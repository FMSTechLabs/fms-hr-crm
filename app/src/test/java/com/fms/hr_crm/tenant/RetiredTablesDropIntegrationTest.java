package com.fms.hr_crm.tenant;

import com.fms.hr_crm.common.db.SchemaAwareLiquibaseFactory;
import com.fms.hr_crm.support.PostgresTestContainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step 1.7: the shared changelog drops the tenant tables that lived in the shared schema before 1.5, and the old
 * lead schema, on a database that still has them. Replays the changelog in a scratch schema shaped like an old one.
 */
@SpringBootTest
@ActiveProfiles("pgtest")
@Import(PostgresTestContainer.class)
class RetiredTablesDropIntegrationTest {

    private static final String OLD_SHARED = "retired_shared_check";

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;

    @Test
    void retiredTablesAndTheLeadSchemaAreDropped() throws Exception {
        // test-only setup of an "old" database; fixed names, no input
        jdbc.execute("create schema " + OLD_SHARED);
        jdbc.execute("create table " + OLD_SHARED + ".leads (id uuid primary key)");
        jdbc.execute("create table " + OLD_SHARED + ".notes (id uuid primary key, lead_id uuid references "
                + OLD_SHARED + ".leads(id))");
        jdbc.execute("create schema if not exists lead");
        jdbc.execute("create table lead.recruiters (id uuid primary key)");

        var liquibase = SchemaAwareLiquibaseFactory.create(dataSource, TenantSchema.SHARED_CHANGELOG, true, OLD_SHARED);
        liquibase.setResourceLoader(new DefaultResourceLoader());
        liquibase.afterPropertiesSet();

        assertThat(jdbc.queryForList("select table_name from information_schema.tables where table_schema = ?",
                String.class, OLD_SHARED)).doesNotContain("leads", "notes").contains("voice_webhook_routes");
        assertThat(jdbc.queryForObject("select count(*) from information_schema.schemata where schema_name = 'lead'",
                Integer.class)).isZero();
    }
}

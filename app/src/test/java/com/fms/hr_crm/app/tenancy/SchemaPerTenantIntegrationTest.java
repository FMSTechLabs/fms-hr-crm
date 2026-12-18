package com.fms.hr_crm.app.tenancy;

import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import com.fms.hr_crm.support.PostgresTestContainer;
import com.fms.hr_crm.support.TestAccess;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Schema-per-tenant on real PostgreSQL (Phase 1.4b): Hibernate work inside a tenant runs in that tenant's schema,
 * work outside any tenant runs in the empty fallback schema, and a pooled connection never keeps a tenant's schema.
 * Since 1.5 every tenant schema has the tenant tables, and a tenant's data is written to its own schema only.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("pgtest")
@Import({PostgresTestContainer.class, TestAccess.class})
class SchemaPerTenantIntegrationTest {

    @Autowired EntityManager entityManager;
    @Autowired TransactionTemplate transactions;
    @Autowired TestAccess access;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mockMvc;

    private int rows(String schema, String table) {
        // test-only check of where rows landed; schema names come from TenantSchemas, never from input
        return jdbc.queryForObject("select count(*) from " + TenantSchemas.requireValid(schema) + "." + table, Integer.class);
    }

    private String schemaHibernateUses() {
        return transactions.execute(status ->
                (String) entityManager.createNativeQuery("select current_schema()").getSingleResult());
    }

    @Test
    void workInsideATenantRunsInItsOwnSchema() {
        var tenantA = access.newTenant();
        var tenantB = access.newTenant();

        assertThat(TenantContext.callAs(tenantA, this::schemaHibernateUses)).isEqualTo(TenantSchemas.forTenant(tenantA));
        assertThat(TenantContext.callAs(tenantB, this::schemaHibernateUses)).isEqualTo(TenantSchemas.forTenant(tenantB));
    }

    @Test
    void workOutsideATenantRunsInTheEmptySchemaEvenOnAReusedConnection() {
        var tenant = access.newTenant();
        for (int i = 0; i < 20; i++) {          // more rounds than the pool has connections
            TenantContext.callAs(tenant, this::schemaHibernateUses);
            assertThat(schemaHibernateUses()).isEqualTo(TenantSchemas.NONE);
        }
    }

    @Test
    void moduleTablesStayReachableFromInsideATenant() {
        var tenant = access.newTenant();
        var count = TenantContext.callAs(tenant, () -> transactions.execute(status ->
                entityManager.createQuery("select count(t) from Tenant t", Long.class).getSingleResult()));
        assertThat(count).isPositive();
    }

    @Test
    void aNewTenantsSchemaHasAllTenantTables() {
        var schema = TenantSchemas.forTenant(access.newTenant());
        var tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = ?", String.class, schema);
        assertThat(tables).contains("tenant_users", "leads", "deals", "voice_calls", "voice_jobs",
                        "recruitment_leads", "recruiters")
                .doesNotContain("voice_webhook_routes");
    }

    @Test
    void aTenantsDataIsWrittenToItsOwnSchemaOnly() throws Exception {
        var tenantA = access.newTenant();
        var tenantB = access.newTenant();

        mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", access.bearer("TENANT_AGENT", tenantA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"firstName\":\"Asha\",\"phone\":\"9876500001\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/leads").header("Authorization", access.bearer("TENANT_AGENT", tenantA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Ravi\",\"phone\":\"+919876500002\"}"))
                .andExpect(status().isCreated());

        assertThat(rows(TenantSchemas.forTenant(tenantA), "leads")).isEqualTo(1);
        assertThat(rows(TenantSchemas.forTenant(tenantB), "leads")).isZero();
        assertThat(rows(TenantSchemas.forTenant(tenantA), "recruitment_leads")).isEqualTo(1);
        assertThat(rows(TenantSchemas.forTenant(tenantB), "recruitment_leads")).isZero();
        mockMvc.perform(get("/api/tenant/admin/leads").header("Authorization", access.bearer("TENANT_ADMIN", tenantB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}

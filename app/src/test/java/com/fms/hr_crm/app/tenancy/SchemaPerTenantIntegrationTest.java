package com.fms.hr_crm.app.tenancy;

import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import com.fms.hr_crm.support.PostgresTestContainer;
import com.fms.hr_crm.support.TestAccess;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Schema-per-tenant on real PostgreSQL (Phase 1.4b): Hibernate work inside a tenant runs in that tenant's schema,
 * work outside any tenant runs in the empty fallback schema, and a pooled connection never keeps a tenant's schema.
 */
@SpringBootTest
@ActiveProfiles("pgtest")
@Import({PostgresTestContainer.class, TestAccess.class})
class SchemaPerTenantIntegrationTest {

    @Autowired EntityManager entityManager;
    @Autowired TransactionTemplate transactions;
    @Autowired TestAccess access;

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
}

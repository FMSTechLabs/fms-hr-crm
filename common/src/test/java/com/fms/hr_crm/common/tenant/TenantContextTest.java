package com.fms.hr_crm.common.tenant;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantContextTest {

    private final UUID tenantA = UUID.randomUUID();
    private final UUID tenantB = UUID.randomUUID();

    @Test
    void outsideATenantTheSchemaIsTheEmptyOne() {
        assertThat(TenantContext.current()).isEmpty();
        assertThat(TenantContext.currentSchema()).isEqualTo(TenantSchemas.NONE);
    }

    @Test
    void callAsSetsTheTenantAndItsSchemaThenClearsIt() {
        var seen = TenantContext.callAs(tenantA, TenantContext::current).orElseThrow();
        assertThat(seen.tenantId()).isEqualTo(tenantA);
        assertThat(seen.schema()).isEqualTo(TenantSchemas.forTenant(tenantA));
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void nestedCallsRestoreTheOuterTenant() {
        TenantContext.runAs(tenantA, () -> {
            TenantContext.runAs(tenantB, () -> assertThat(TenantContext.currentTenantId()).contains(tenantB));
            assertThat(TenantContext.currentTenantId()).contains(tenantA);
        });
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void theTenantIsClearedEvenWhenTheWorkFails() {
        assertThatThrownBy(() -> TenantContext.runAs(tenantA, () -> {
            throw new IllegalStateException("boom");
        })).hasMessage("boom");
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void executorRunsWorkAsTheTenant() {
        var executor = new TenantExecutor();
        assertThat(executor.callAs(tenantA, TenantContext::currentTenantId)).contains(tenantA);
        executor.runAs(tenantB, () -> assertThat(TenantContext.currentTenantId()).contains(tenantB));
        assertThat(TenantContext.current()).isEmpty();
    }
}

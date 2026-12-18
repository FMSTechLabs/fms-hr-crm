package com.fms.hr_crm.common.tenant;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantSchemasTest {

    @Test
    void schemaIsDerivedFromTheTenantId() {
        var id = UUID.fromString("0bed2096-71e3-4d52-9a9d-7a56763c5d44");
        assertThat(TenantSchemas.forTenant(id)).isEqualTo("tenant_0bed209671e34d529a9d7a56763c5d44");
        assertThat(TenantSchemas.isTenantSchema(TenantSchemas.forTenant(id))).isTrue();
    }

    @Test
    void onlyWellFormedNamesAreAccepted() {
        assertThat(TenantSchemas.requireValid(TenantSchemas.NONE)).isEqualTo("no_tenant");
        for (var bad : new String[]{null, "auth", "public", "tenant_x", "tenant_0bed209671e34d529a9d7a56763c5d44; drop",
                "TENANT_0BED209671E34D529A9D7A56763C5D44"}) {
            assertThatThrownBy(() -> TenantSchemas.requireValid(bad)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void aTenantIdIsRequired() {
        assertThatThrownBy(() -> TenantSchemas.forTenant(null)).isInstanceOf(IllegalArgumentException.class);
    }
}

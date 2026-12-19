package com.fms.hr_crm.app.tenancy;

import com.fms.hr_crm.common.tenant.TenantContext;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

/** Tells Hibernate which schema a new session uses: the current tenant's, or the empty one outside a tenant. */
public class CurrentTenantSchemaResolver implements CurrentTenantIdentifierResolver<String> {

    @Override
    public String resolveCurrentTenantIdentifier() {
        return TenantContext.currentSchema();
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }

    @Override
    public boolean isRoot(String schema) {
        return false;
    }
}

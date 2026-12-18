package com.fms.hr_crm.common.api.tenant;

import java.util.UUID;

/**
 * Creates and upgrades a tenant's own database schema (implemented in the tenant module, which owns the tenant
 * tables and their changelog). Used by platform when a tenant is created.
 */
public interface TenantSchemaApi {

    /** Creates the tenant's schema if missing and brings its tables up to date. Safe to call again. */
    void provisionSchema(UUID tenantId);
}

package com.fms.hr_crm.common.tenant;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Names of tenant schemas. A tenant's schema is derived from its id ({@code tenant_} + the id's 32 hex digits), so it
 * never comes from a request and needs no look-up. {@link #NONE} is an empty schema every connection points at when no
 * tenant is set, so a tenant query run outside a tenant fails instead of reading another tenant's data.
 */
public final class TenantSchemas {

    /** Empty schema used when no tenant is active. */
    public static final String NONE = "no_tenant";

    /**
     * Schema holding a reference copy of every per-tenant table, for Hibernate's start-up validation only (it is the
     * tenant module's shared schema). Requests never run in it.
     */
    public static final String REFERENCE = "tenant";

    private static final Pattern TENANT_SCHEMA = Pattern.compile("^tenant_[0-9a-f]{32}$");

    private TenantSchemas() {
    }

    public static String forTenant(UUID tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("A tenant schema needs a tenant id");
        }
        return "tenant_" + tenantId.toString().replace("-", "");
    }

    public static boolean isTenantSchema(String name) {
        return name != null && TENANT_SCHEMA.matcher(name).matches();
    }

    /** The name itself if it is {@link #NONE} or a well-formed tenant schema; anything else is refused. */
    public static String requireValid(String name) {
        if (NONE.equals(name) || isTenantSchema(name)) {
            return name;
        }
        throw new IllegalArgumentException("Not a tenant schema name: " + name);
    }
}

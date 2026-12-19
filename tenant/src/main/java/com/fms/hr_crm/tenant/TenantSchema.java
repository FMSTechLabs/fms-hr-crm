package com.fms.hr_crm.tenant;

/**
 * Database schemas of the tenant module (the tenant CRM and AI Calling Centre).
 * <ul>
 *   <li>Each tenant's tables live in that tenant's own schema ({@code tenant_<id>}); the entities name no schema and
 *       follow the current tenant. {@link #CHANGELOG} creates them and runs in every tenant schema.</li>
 *   <li>{@link #NAME} is the module's shared schema: tables that span tenants ({@link #SHARED_CHANGELOG}, e.g. webhook
 *       routes). It still holds the retired tenant tables from before step 1.5 (unused, kept until a planned drop).
 *       Hibernate validates the entities against {@code TenantSchemas.REFERENCE}.</li>
 * </ul>
 */
public final class TenantSchema {

    public static final String NAME = "tenant";
    public static final String CHANGELOG = "classpath:db/changelog/tenant/db.changelog-master.xml";
    public static final String SHARED_CHANGELOG = "classpath:db/changelog/tenant/db.changelog-shared.xml";

    private TenantSchema() {
    }
}

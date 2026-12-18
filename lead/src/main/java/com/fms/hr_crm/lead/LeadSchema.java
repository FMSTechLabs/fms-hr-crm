package com.fms.hr_crm.lead;

/**
 * Database tables of the lead module (recruitment leads and recruiters). Since SaaS step 1.5 they live in each
 * tenant's own schema: entities name no schema and follow the current tenant, and {@link #TENANT_CHANGELOG} runs in
 * every tenant schema. The old shared {@code lead} schema ({@link #NAME}) is no longer used or migrated.
 */
public final class LeadSchema {

    /** Old shared schema, kept only so existing databases can be cleaned up later. */
    public static final String NAME = "lead";
    public static final String TENANT_CHANGELOG = "classpath:db/changelog/lead/db.changelog-tenant.xml";

    private LeadSchema() {
    }
}

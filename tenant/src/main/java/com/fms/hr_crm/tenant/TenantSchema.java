package com.fms.hr_crm.tenant;

/**
 * The database schema owned by the tenant module (the tenant CRM and AI Calling Centre tables).
 * Entities name it in {@code @Table(schema = ...)} and the module's Liquibase changelog runs inside it.
 */
public final class TenantSchema {

    public static final String NAME = "tenant";
    public static final String CHANGELOG = "classpath:db/changelog/tenant/db.changelog-master.xml";

    private TenantSchema() {
    }
}

package com.fms.hr_crm.platform;

/**
 * The database schema owned by the platform module (tenants and the audit log).
 * Entities name it in {@code @Table(schema = ...)} and the module's Liquibase changelog runs inside it.
 */
public final class PlatformSchema {

    public static final String NAME = "platform";
    public static final String CHANGELOG = "classpath:db/changelog/platform/db.changelog-master.xml";

    private PlatformSchema() {
    }
}

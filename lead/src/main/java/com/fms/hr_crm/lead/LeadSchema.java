package com.fms.hr_crm.lead;

/**
 * The database schema owned by the lead module (recruitment leads and recruiters).
 * Entities name it in {@code @Table(schema = ...)} and the module's Liquibase changelog runs inside it.
 */
public final class LeadSchema {

    public static final String NAME = "lead";
    public static final String CHANGELOG = "classpath:db/changelog/lead/db.changelog-master.xml";

    private LeadSchema() {
    }
}

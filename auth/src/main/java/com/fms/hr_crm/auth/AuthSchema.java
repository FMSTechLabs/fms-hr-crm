package com.fms.hr_crm.auth;

/**
 * The database schema owned by the auth module (users and refresh tokens).
 * Entities name it in {@code @Table(schema = ...)} and the module's Liquibase changelog runs inside it.
 */
public final class AuthSchema {

    public static final String NAME = "auth";
    public static final String CHANGELOG = "classpath:db/changelog/auth/db.changelog-master.xml";

    private AuthSchema() {
    }
}

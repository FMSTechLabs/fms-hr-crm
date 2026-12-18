package com.fms.hr_crm.platform.model.entity;

/**
 * Steps of provisioning a tenant, in the order they run. Every step is idempotent, so a retry may repeat one whose
 * completion was not recorded.
 */
public enum ProvisioningStep {
    /** Creates the tenant's schema and runs every per-tenant changelog in it. */
    CREATE_SCHEMA,
    /** Creates the first admin's login in auth (needs the password, which is never stored). */
    CREATE_ADMIN_LOGIN,
    /** Creates the first admin's profile in the tenant's schema. */
    CREATE_ADMIN_PROFILE,
    /** Creates the tenant's starting data, such as company settings from what the customer entered. */
    INITIALIZE_DEFAULTS,
    /** Gives the tenant its target status, so it can be used. */
    ACTIVATE
}

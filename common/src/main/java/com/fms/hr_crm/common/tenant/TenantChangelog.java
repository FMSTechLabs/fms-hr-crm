package com.fms.hr_crm.common.tenant;

/**
 * A module's Liquibase changelog for tables that live in every tenant's own schema. Each module with per-tenant
 * tables registers one as a bean; the tenant module runs them all, in bean order, in every tenant schema and in the
 * reference schema ({@link TenantSchemas#REFERENCE}).
 *
 * @param module    owning module, for logs
 * @param changelog classpath location of the changelog
 */
public record TenantChangelog(String module, String changelog) {}

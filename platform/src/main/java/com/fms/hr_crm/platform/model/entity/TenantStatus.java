package com.fms.hr_crm.platform.model.entity;

/**
 * Lifecycle of a tenant. Only TRIAL and ACTIVE tenants can be used (see the per-request access check).
 * PROVISIONING while its schema, first admin and profile are being set up; PROVISIONING_FAILED when a step failed
 * and a platform admin can retry ({@code TenantProvisioningService}).
 */
public enum TenantStatus {
    PROVISIONING,
    PROVISIONING_FAILED,
    TRIAL,
    ACTIVE,
    SUSPENDED,
    INACTIVE
}

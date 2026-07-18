package com.fms.hr_crm.common.model;

/** Mirrors the UserRole enum in hr-auth-service. Used when provisioning users. */
public enum UserRole {
    PLATFORM_ADMIN,
    PLATFORM_AGENT,
    PLATFORM_VIEWER,
    TENANT_ADMIN,
    TENANT_AGENT,
    TENANT_VIEWER

}

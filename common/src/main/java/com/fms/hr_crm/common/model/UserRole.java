package com.fms.hr_crm.common.model;

/** Roles of every user (platform and tenant); the auth module stores them. Used when provisioning users. */
public enum UserRole {
    PLATFORM_ADMIN,
    PLATFORM_AGENT,
    PLATFORM_VIEWER,
    TENANT_ADMIN,
    TENANT_AGENT,
    TENANT_VIEWER

}

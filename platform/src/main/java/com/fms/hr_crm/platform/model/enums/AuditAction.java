package com.fms.hr_crm.platform.model.enums;

/** Typed audit action codes — replaces magic strings throughout the service layer. */
public enum AuditAction {
    // Tenant lifecycle
    TENANT_CREATED,
    TENANT_UPDATED,
    TENANT_DELETED,
    TENANT_PROVISIONING_RETRIED,

    // Status transitions
    TENANT_ACTIVATED,
    TENANT_SUSPENDED,
    TENANT_DEACTIVATED,

    // Admin provisioning
    FIRST_ADMIN_CREATED,
    ADMIN_PROVISIONED,

    // Subscription
    SUBSCRIPTION_UPDATED,
    SUBSCRIPTION_RENEWED,
    SUBSCRIPTION_CANCELLED,
    SUBSCRIPTION_UPGRADED,
    SUBSCRIPTION_DOWNGRADED,

    // License
    LICENSE_UPDATED,

    // Support
    PASSWORD_RESET,
    USER_UNLOCKED,
    // Customer requests (support, data export, cancellation)
    ACCOUNT_REQUEST_CREATED,
    ACCOUNT_REQUEST_UPDATED,
    // Plans
    PLAN_CREATED,
    PLAN_UPDATED,
    // Billing
    SUBSCRIPTION_STATUS_CHANGED,
    INVOICE_ISSUED,
    INVOICE_UPDATED,
    PAYMENT_SUBMITTED,
    PAYMENT_CONFIRMED,
    PAYMENT_REJECTED,
    PAYMENT_REFUNDED,
    BILLING_SETTINGS_UPDATED
}

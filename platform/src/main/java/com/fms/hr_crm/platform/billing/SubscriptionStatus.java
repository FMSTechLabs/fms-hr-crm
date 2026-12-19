package com.fms.hr_crm.platform.billing;

/**
 * Where a tenant's subscription stands. Independent of the tenant's own status (provisioning, suspended for abuse):
 * this one is only about paying.
 */
public enum SubscriptionStatus {
    /** Free trial running. */
    TRIAL,
    /** Paid for the current period. */
    ACTIVE,
    /** The paid period ended and its renewal is unpaid; full access until the grace period ends. */
    PAST_DUE,
    /** The trial ended without a payment; full access until the grace period ends. */
    GRACE_PERIOD,
    /** Grace ran out unpaid: read-only access, data kept, paying restores it. */
    SUSPENDED,
    /** The customer cancelled; full access until the trial or paid period ends. */
    CANCELLED,
    /** Ended (cancelled, or suspended too long): read-only access, data kept, paying restores it. */
    EXPIRED;

    /** Whether the customer can still change data. */
    public boolean writable() {
        return this != SUSPENDED && this != EXPIRED;
    }
}

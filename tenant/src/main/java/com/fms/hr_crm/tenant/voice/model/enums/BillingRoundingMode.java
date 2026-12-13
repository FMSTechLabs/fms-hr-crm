package com.fms.hr_crm.tenant.voice.model.enums;

/** How a call's duration is rounded to the provider's billing interval. */
public enum BillingRoundingMode {
    /** Any started interval is billed in full (most telecom billing). */
    UP,
    /** Rounded to the nearest interval (half an interval or more rounds up). */
    NEAREST,
    /** Billed per second, ignoring the interval. */
    EXACT
}

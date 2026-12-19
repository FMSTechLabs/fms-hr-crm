package com.fms.hr_crm.common.observability;

/**
 * Names of the business metrics, in one place so dashboards and alerts can rely on them
 * (Prometheus turns the dots into underscores and adds {@code _total} to counters). See docs/RUNBOOK.md.
 */
public final class MetricNames {

    /** Tenant provisioning runs that ended; tags {@code result} (success, failed) and {@code step} on failure. */
    public static final String PROVISIONING = "hrcrm.tenants.provisioning";
    /** Online sign-ups; tag {@code result} (created, repeat, spam). */
    public static final String SIGN_UPS = "hrcrm.signups";
    /** Outbox emails; tag {@code result} (queued, sent, retry, dead). */
    public static final String EMAILS = "hrcrm.emails";
    /** Payment events; tag {@code event} (reported, confirmed, rejected, refunded). */
    public static final String PAYMENTS = "hrcrm.payments";
    /** AI calls that ended; tags {@code status} and {@code outcome}. */
    public static final String VOICE_CALLS = "hrcrm.voice.calls.finished";
    /** Claude requests; tags {@code feature} and {@code result} (ok, error). */
    public static final String AI_REQUESTS = "hrcrm.ai.requests";
    /** Claude tokens; tags {@code feature} and {@code kind} (input, output). */
    public static final String AI_TOKENS = "hrcrm.ai.tokens";

    private MetricNames() {
    }
}

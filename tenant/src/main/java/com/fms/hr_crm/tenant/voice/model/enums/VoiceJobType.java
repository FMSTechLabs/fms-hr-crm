package com.fms.hr_crm.tenant.voice.model.enums;

/** Background work for the AI Calling Centre. Each type has exactly one handler. */
public enum VoiceJobType {
    /** Ask the provider to place a queued call. */
    DIAL_CALL,
    /** Fetch the call's status from the provider, as a fallback when webhooks are late or lost. */
    POLL_CALL,
    /** Retry a stored webhook that could not be applied yet (e.g. it arrived before the call id was saved). */
    PROCESS_WEBHOOK,
    /** Sandbox only: deliver one simulated provider webhook through the normal webhook path. */
    SANDBOX_DELIVER
}

package com.fms.hr_crm.tenant.voice.model.enums;

public enum VoiceWebhookStatus {
    /** Stored, not applied yet (e.g. waiting for the call to be known). */
    PENDING,
    PROCESSED,
    /** No matching call after all retries, or the payload could not be applied. */
    FAILED
}

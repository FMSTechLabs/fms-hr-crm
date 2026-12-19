package com.fms.hr_crm.tenant.voice.campaign;

/** Where one lead is in a campaign. */
public enum CampaignLeadStatus {
    /** Waiting for a call (first try or a retry at {@code nextAttemptAt}). */
    PENDING,
    /** A call is under way. */
    CALLING,
    /** Reached: the call was answered. */
    DONE,
    /** Not called: no number, do not call, on the do-not-call list, or the lead is gone. */
    SKIPPED,
    /** Every attempt went unanswered. */
    EXHAUSTED
}

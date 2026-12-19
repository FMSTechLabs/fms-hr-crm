package com.fms.hr_crm.tenant.voice.compliance;

/** Why a number must not be called. */
public enum SuppressionReason {
    /** The person asked on a call not to be called again. */
    OPT_OUT,
    /** On a national do-not-disturb / do-not-call register. */
    DND,
    INVALID_NUMBER,
    /** Added by someone at the agency. */
    MANUAL
}

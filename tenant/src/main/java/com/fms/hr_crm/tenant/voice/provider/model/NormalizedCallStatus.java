package com.fms.hr_crm.tenant.voice.provider.model;

import java.util.EnumSet;
import java.util.Set;

/** Provider-independent call status. */
public enum NormalizedCallStatus {
    QUEUED,
    RINGING,
    IN_PROGRESS,
    COMPLETED,
    NO_ANSWER,
    BUSY,
    FAILED,
    INVALID_NUMBER,
    CANCELLED,
    UNKNOWN;

    private static final Set<NormalizedCallStatus> TERMINAL =
            EnumSet.of(COMPLETED, NO_ANSWER, BUSY, FAILED, INVALID_NUMBER, CANCELLED);

    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }

    public boolean wasAnswered() {
        return this == IN_PROGRESS || this == COMPLETED;
    }
}

package com.fms.hr_crm.tenant.voice.model.enums;

import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * A call's status as the CRM tracks it. Moves forward only ({@link #rank()}), so a late or out-of-order
 * webhook can never move a finished call back to "ringing".
 */
public enum VoiceCallStatus {
    QUEUED(0),
    DIALING(1),
    RINGING(2),
    IN_PROGRESS(3),
    COMPLETED(4),
    NO_ANSWER(4),
    BUSY(4),
    FAILED(4),
    INVALID_NUMBER(4),
    CANCELLED(4);

    public static final Set<VoiceCallStatus> ACTIVE = EnumSet.of(QUEUED, DIALING, RINGING, IN_PROGRESS);
    public static final Set<VoiceCallStatus> LIVE_ON_PROVIDER = EnumSet.of(DIALING, RINGING, IN_PROGRESS);

    private final int rank;

    VoiceCallStatus(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    public boolean isTerminal() {
        return rank == 4;
    }

    /** Maps a provider status; {@code UNKNOWN} has no CRM equivalent and yields null (no status change). */
    public static VoiceCallStatus from(NormalizedCallStatus status) {
        return switch (status) {
            case QUEUED -> DIALING;          // the provider has accepted the call; dialing is under way
            case RINGING -> RINGING;
            case IN_PROGRESS -> IN_PROGRESS;
            case COMPLETED -> COMPLETED;
            case NO_ANSWER -> NO_ANSWER;
            case BUSY -> BUSY;
            case FAILED -> FAILED;
            case INVALID_NUMBER -> INVALID_NUMBER;
            case CANCELLED -> CANCELLED;
            case UNKNOWN -> null;
        };
    }
}

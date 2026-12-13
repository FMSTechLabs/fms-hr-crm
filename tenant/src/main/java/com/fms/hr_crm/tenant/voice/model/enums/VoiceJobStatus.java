package com.fms.hr_crm.tenant.voice.model.enums;

/** {@code DEAD} is the dead-letter state: the job gave up and needs a person to look at it. */
public enum VoiceJobStatus {
    PENDING,
    RUNNING,
    DONE,
    DEAD
}

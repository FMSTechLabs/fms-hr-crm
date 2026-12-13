package com.fms.hr_crm.tenant.voice.exception;

/** The call cannot be placed or changed right now (active call, cooldown, already finished). Mapped to 409. */
public class VoiceCallConflictException extends RuntimeException {

    public VoiceCallConflictException(String message) {
        super(message);
    }
}

package com.fms.hr_crm.tenant.voice.model.dto.response;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCallEvent;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallEventSource;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;

import java.time.Instant;

public record VoiceCallEventResponse(
        String eventType,
        VoiceCallStatus status,
        VoiceCallEventSource source,
        Instant occurredAt,
        String detail
) {
    public static VoiceCallEventResponse from(VoiceCallEvent e) {
        return new VoiceCallEventResponse(e.getEventType(), e.getStatus(), e.getSource(), e.getOccurredAt(), e.getDetail());
    }
}

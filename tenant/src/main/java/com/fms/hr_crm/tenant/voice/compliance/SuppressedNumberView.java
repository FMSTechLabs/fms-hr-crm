package com.fms.hr_crm.tenant.voice.compliance;

import java.time.Instant;
import java.util.UUID;

public record SuppressedNumberView(UUID id, String phone, SuppressionReason reason, String note, UUID sourceCallId,
                                   Instant createdAt) {

    static SuppressedNumberView from(SuppressedNumber n) {
        return new SuppressedNumberView(n.getId(), n.getPhoneE164(), n.getReason(), n.getNote(), n.getSourceCallId(),
                n.getCreatedAt());
    }
}

package com.fms.hr_crm.tenant.voice.model.dto.response;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.model.PhoneNumbers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/** A call as shown in lists. The phone number is masked. */
public record VoiceCallResponse(
        UUID id,
        UUID leadId,
        String leadName,
        UUID providerConfigId,
        String providerName,
        ProviderType providerType,
        String phoneMasked,
        VoiceCallStatus status,
        boolean active,
        String outcome,
        Integer durationSec,
        BigDecimal estimatedCost,
        BigDecimal providerCost,
        String costCurrency,
        String errorCode,
        Instant dialedAt,
        Instant answeredAt,
        Instant endedAt,
        LocalDateTime createdAt
) {
    public static VoiceCallResponse from(VoiceCall c, String leadName, String providerName) {
        return new VoiceCallResponse(c.getId(), c.getLeadId(), leadName, c.getProviderConfigId(), providerName,
                c.getProviderType(), PhoneNumbers.mask(c.getPhoneE164()), c.getStatus(), !c.getStatus().isTerminal(),
                c.getOutcome(), c.getDurationSec(), c.getEstimatedCost(), c.getProviderCost(), c.getCostCurrency(),
                c.getErrorCode(), c.getDialedAt(), c.getAnsweredAt(), c.getEndedAt(), c.getCreatedAt());
    }
}

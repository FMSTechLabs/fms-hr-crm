package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.account.AccountRequest;

import java.time.LocalDateTime;
import java.util.UUID;

/** A customer's request, for platform staff. */
public record AccountRequestResponse(UUID id, UUID tenantId, String tenantName, String type, String status,
                                     String subject, String message, String requestedBy, String resolutionNote,
                                     String handledBy, LocalDateTime createdAt, LocalDateTime resolvedAt) {

    public static AccountRequestResponse from(AccountRequest r, String tenantName) {
        return new AccountRequestResponse(r.getId(), r.getTenantId(), tenantName, r.getType().name(),
                r.getStatus().name(), r.getSubject(), r.getMessage(), r.getRequestedBy(), r.getResolutionNote(),
                r.getHandledBy(), r.getCreatedAt(), r.getResolvedAt());
    }
}

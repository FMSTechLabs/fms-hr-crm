package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.Deal;
import com.fms.hr_crm.tenant.model.enums.DealStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record DealResponse(
        UUID id,
        UUID tenantId,
        UUID propertyId,
        UUID clientId,
        UUID agentId,
        DealStatus status,
        BigDecimal salePrice,
        BigDecimal commission,
        LocalDateTime closedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static DealResponse from(Deal d) {
        return new DealResponse(d.getId(), d.getTenantId(), d.getPropertyId(), d.getClientId(),
                d.getAgentId(), d.getStatus(), d.getSalePrice(), d.getCommission(),
                d.getClosedAt(), d.getCreatedAt(), d.getUpdatedAt());
    }
}

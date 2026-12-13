package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.Property;
import com.fms.hr_crm.tenant.model.enums.PropertyCategory;
import com.fms.hr_crm.tenant.model.enums.PropertyStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PropertyResponse(
        UUID id,
        UUID tenantId,
        String title,
        String description,
        PropertyCategory category,
        PropertyStatus status,
        BigDecimal price,
        String address,
        String city,
        Integer bedrooms,
        Integer bathrooms,
        BigDecimal areaSqFt,
        UUID ownerId,
        UUID assignedAgentId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static PropertyResponse from(Property p) {
        return new PropertyResponse(p.getId(), p.getTenantId(), p.getTitle(), p.getDescription(),
                p.getCategory(), p.getStatus(), p.getPrice(), p.getAddress(), p.getCity(),
                p.getBedrooms(), p.getBathrooms(), p.getAreaSqFt(), p.getOwnerId(),
                p.getAssignedAgentId(), p.getCreatedAt(), p.getUpdatedAt());
    }
}

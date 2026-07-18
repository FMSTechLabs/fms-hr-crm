package com.fms.hr_crm.tenant.model.dto.request;

import com.fms.hr_crm.tenant.model.enums.PropertyCategory;
import com.fms.hr_crm.tenant.model.enums.PropertyStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record UpdatePropertyRequest(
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
        UUID assignedAgentId
) {}

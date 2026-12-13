package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.OfficeLocation;

import java.time.LocalDateTime;
import java.util.UUID;

public record OfficeLocationResponse(
        UUID id,
        UUID tenantId,
        String name,
        String address,
        String city,
        String phone,
        boolean isHeadquarters,
        LocalDateTime createdAt
) {
    public static OfficeLocationResponse from(OfficeLocation o) {
        return new OfficeLocationResponse(o.getId(), o.getTenantId(), o.getName(), o.getAddress(),
                o.getCity(), o.getPhone(), o.isHeadquarters(), o.getCreatedAt());
    }
}

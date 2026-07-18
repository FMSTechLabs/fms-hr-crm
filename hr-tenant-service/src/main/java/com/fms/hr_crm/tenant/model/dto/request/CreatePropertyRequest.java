package com.fms.hr_crm.tenant.model.dto.request;

import com.fms.hr_crm.tenant.model.enums.PropertyCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record CreatePropertyRequest(
        @NotBlank String title,
        String description,
        @NotNull PropertyCategory category,
        BigDecimal price,
        String address,
        String city,
        Integer bedrooms,
        Integer bathrooms,
        BigDecimal areaSqFt,
        UUID ownerId
) {}

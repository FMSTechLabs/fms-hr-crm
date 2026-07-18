package com.fms.hr_crm.tenant.model.dto.request;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateDealRequest(
        @NotNull UUID propertyId,
        @NotNull UUID clientId,
        BigDecimal salePrice,
        BigDecimal commission
) {}

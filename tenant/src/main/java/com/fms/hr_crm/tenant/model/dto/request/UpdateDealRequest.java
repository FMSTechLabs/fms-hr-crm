package com.fms.hr_crm.tenant.model.dto.request;

import com.fms.hr_crm.tenant.model.enums.DealStatus;

import java.math.BigDecimal;

public record UpdateDealRequest(
        DealStatus status,
        BigDecimal salePrice,
        BigDecimal commission
) {}

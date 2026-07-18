package com.fms.hr_crm.tenant.model.dto.request;

import jakarta.validation.constraints.NotBlank;

public record CreateOfficeLocationRequest(
        @NotBlank String name,
        String address,
        String city,
        String phone,
        boolean isHeadquarters
) {}

package com.fms.hr_crm.tenant.model.dto.request;

public record UpdateCompanySettingsRequest(
        String companyName,
        String logoUrl,
        String timezone,
        String currency,
        String leadSources
) {}

package com.fms.hr_crm.tenant.model.dto.response;

import com.fms.hr_crm.tenant.model.entity.CompanySettings;

import java.time.LocalDateTime;
import java.util.UUID;

public record CompanySettingsResponse(
        UUID id,
        UUID tenantId,
        String companyName,
        String logoUrl,
        String timezone,
        String currency,
        String leadSources,
        LocalDateTime updatedAt
) {
    public static CompanySettingsResponse from(CompanySettings s) {
        return new CompanySettingsResponse(s.getId(), s.getTenantId(), s.getCompanyName(),
                s.getLogoUrl(), s.getTimezone(), s.getCurrency(), s.getLeadSources(), s.getUpdatedAt());
    }
}

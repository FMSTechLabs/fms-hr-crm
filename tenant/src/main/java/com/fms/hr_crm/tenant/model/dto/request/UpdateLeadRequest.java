package com.fms.hr_crm.tenant.model.dto.request;

import com.fms.hr_crm.tenant.model.enums.LeadStatus;

public record UpdateLeadRequest(
        String firstName,
        String lastName,
        String email,
        String phone,
        String source,
        LeadStatus status,
        String notes
) {}

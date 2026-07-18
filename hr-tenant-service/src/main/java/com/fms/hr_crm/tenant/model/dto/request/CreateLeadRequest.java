package com.fms.hr_crm.tenant.model.dto.request;

import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import jakarta.validation.constraints.NotBlank;

public record CreateLeadRequest(
        @NotBlank String firstName,
        String lastName,
        String email,
        String phone,
        String source,
        LeadStatus status,
        String notes
) {}

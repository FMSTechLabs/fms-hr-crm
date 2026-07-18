package com.fms.hr_crm.tenant.model.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignLeadRequest(
        @NotNull UUID agentId
) {}

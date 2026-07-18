package com.fms.hr_crm.tenant.model.dto.request;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record CreateTeamRequest(
        @NotBlank String name,
        String description,
        UUID leadAgentId
) {}

package com.fms.hr_crm.auth.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record SwitchTenantRequest(@NotNull UUID tenantId) {}

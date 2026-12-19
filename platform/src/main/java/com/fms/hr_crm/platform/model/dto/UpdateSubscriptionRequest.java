package com.fms.hr_crm.platform.model.dto;

import jakarta.validation.constraints.NotBlank;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record UpdateSubscriptionRequest(
        @NotBlank String plan,
        LocalDateTime expiresAt
) {}
package com.fms.hr_crm.auth.dto;

/**
 * Returned by GET /auth/validate: whether a JWT is valid and who it belongs to.
 */
import java.util.UUID;

public record TokenValidationResponse(
        boolean valid,
        String email,
        UUID userId,
        String role,
        UUID tenantId,
        String userType
) {}

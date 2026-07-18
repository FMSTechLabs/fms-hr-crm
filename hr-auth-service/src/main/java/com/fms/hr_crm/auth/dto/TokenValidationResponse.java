package com.fms.hr_crm.auth.dto;

/**
 * Returned by GET /auth/validate — consumed by other services and the gateway
 * to authorise requests without re-validating the JWT themselves.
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

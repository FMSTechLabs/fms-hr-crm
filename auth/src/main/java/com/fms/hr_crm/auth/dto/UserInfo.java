package com.fms.hr_crm.auth.dto;

import java.util.UUID;

/**
 * Embedded in LoginResponse — the React app uses these fields to decide
 * which dashboard to render (PLATFORM vs TENANT) and what menu items to show.
 */
public record UserInfo(
        UUID id,
        String name,
        String email,
        String role,
        UUID tenantId,
        String userType,
        boolean emailVerified
) {}

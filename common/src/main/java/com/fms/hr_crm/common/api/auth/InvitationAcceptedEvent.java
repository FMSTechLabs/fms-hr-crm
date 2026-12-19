package com.fms.hr_crm.common.api.auth;

import java.util.UUID;

/**
 * Published by auth after an invitation is accepted and committed, so other modules can activate their own records
 * of the user (for example the tenant module's user profile).
 *
 * @param tenantId NULL for platform staff
 */
public record InvitationAcceptedEvent(UUID userId, UUID tenantId, String email) {}

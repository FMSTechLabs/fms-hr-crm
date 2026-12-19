package com.fms.hr_crm.common.security;

import java.util.UUID;

/**
 * The claims of an access token that passed {@link AccessTokenVerifier}: signature, expiry and a live session.
 *
 * @param tenantId     null for platform users
 * @param membershipId null for platform users
 */
public record VerifiedToken(String email, UUID userId, String role, UUID tenantId, String userType,
                            UUID sessionId, UUID membershipId) {

    /** Request attribute the module security filters store the verified token under (read by TenantContextFilter). */
    public static final String REQUEST_ATTRIBUTE = VerifiedToken.class.getName();
}

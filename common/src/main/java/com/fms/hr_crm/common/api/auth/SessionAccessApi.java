package com.fms.hr_crm.common.api.auth;

import java.util.UUID;

/**
 * Whether a login session may still be used (implemented in the auth module).
 * Called for every authenticated request, so suspensions, logouts and password resets take effect at once
 * instead of when the access token expires.
 */
public interface SessionAccessApi {

    /**
     * True only if the session is open and not expired, its user is ACTIVE, its tenant membership (if any) is
     * ACTIVE, and its tenant (if any) is ACTIVE or on TRIAL. Results may be cached for a few seconds; every change
     * that ends access evicts the cache.
     */
    boolean isAccessAllowed(UUID sessionId);
}

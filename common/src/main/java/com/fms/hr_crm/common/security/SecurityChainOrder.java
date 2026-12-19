package com.fms.hr_crm.common.security;

import org.springframework.core.Ordered;

/**
 * Order of the security filter chains in the single app. Each module owns the chain for its own
 * URL prefix (its {@code securityMatcher}); the app's fallback chain catches everything else.
 */
public final class SecurityChainOrder {

    public static final int AUTH = 10;
    public static final int PUBLIC = 15;
    public static final int PLATFORM = 20;
    public static final int NOTIFICATION = 25;
    public static final int TENANT = 30;
    public static final int FALLBACK = Ordered.LOWEST_PRECEDENCE;

    private SecurityChainOrder() {
    }
}

package com.fms.hr_crm.common.api.platform;

import java.util.Set;

/**
 * What a tenant may do under its subscription right now.
 *
 * @param writable false while suspended or expired: the customer can read their data and pay, nothing else
 * @param message  why it is read-only, for the customer; null when writable
 * @param features the plan's feature flags (e.g. AI_CALLING, CUSTOM_ROLES)
 */
public record SubscriptionAccess(String status, String planCode, boolean writable, String message,
                                 Set<String> features, PlanLimits limits) {

    public boolean has(String feature) {
        return features.contains(feature);
    }
}

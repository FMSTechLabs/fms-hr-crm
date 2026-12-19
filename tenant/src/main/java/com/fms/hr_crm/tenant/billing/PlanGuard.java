package com.fms.hr_crm.tenant.billing;

import com.fms.hr_crm.common.api.platform.SubscriptionAccess;
import com.fms.hr_crm.common.api.platform.SubscriptionAccessApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Server-side checks of the tenant's plan: features it includes and limits it sets. Limits come from the plan data
 * the platform staff edit, never from code. Reaching a limit only blocks adding more: nothing is removed.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PlanGuard {

    public static final String CUSTOM_ROLES = "CUSTOM_ROLES";
    public static final String AI_CALLING = "AI_CALLING";

    private final SubscriptionAccessApi subscriptions;
    private final TenantUsageService usage;

    /** Throws when the plan does not include {@code feature}. */
    public void requireFeature(UUID tenantId, String feature, String what) {
        var access = subscriptions.access(tenantId);
        if (!access.has(feature)) {
            log.info("Tenant {} on plan {} tried {} without the {} feature", tenantId, access.planCode(), what, feature);
            throw new PlanLimitException(what + " is not included in your plan. Upgrade on the Billing page to use it.");
        }
    }

    /** Throws when the plan's team limit is reached. */
    public void assertCanAddTeam(UUID tenantId) {
        var limit = subscriptions.access(tenantId).limits().maxTeams();
        long current = usage.usage(tenantId).teams();
        if (limit != null && current >= limit) {
            throw limitReached(tenantId, "teams", current, limit);
        }
    }

    /** Throws when adding a user would pass the plan's total user limit. */
    public void assertCanAddUser(UUID tenantId) {
        var limit = subscriptions.access(tenantId).limits().maxUsers();
        long current = usage.usage(tenantId).users();
        if (limit != null && current >= limit) {
            throw limitReached(tenantId, "users", current, limit);
        }
    }

    /** Throws when the plan has no AI calling, or this month's AI minutes or calls are used up. */
    public void assertCanStartAiCall(UUID tenantId) {
        requireFeature(tenantId, AI_CALLING, "AI calling");
        SubscriptionAccess access = subscriptions.access(tenantId);
        var used = usage.usage(tenantId);
        var minutes = access.limits().aiMinutesPerMonth();
        if (minutes != null && used.aiMinutesThisMonth() >= minutes) {
            throw limitReached(tenantId, "AI minutes this month", used.aiMinutesThisMonth(), minutes);
        }
        var callsLimit = access.limits().aiCallsPerMonth();
        if (callsLimit != null && used.aiCallsThisMonth() >= callsLimit) {
            throw limitReached(tenantId, "AI calls this month", used.aiCallsThisMonth(), callsLimit);
        }
    }

    /** Throws when storing {@code extraBytes} more would pass the plan's storage limit. */
    public void assertCanStore(UUID tenantId, long extraBytes) {
        var limitMb = subscriptions.access(tenantId).limits().storageLimitMb();
        if (limitMb == null) {
            return;
        }
        var used = usage.usage(tenantId);
        if (used.storageBytes() + extraBytes > limitMb * 1024L * 1024L) {
            throw limitReached(tenantId, "MB of document storage", used.storageMb(), limitMb);
        }
    }

    private PlanLimitException limitReached(UUID tenantId, String what, long current, long limit) {
        log.info("Plan limit reached for tenant {}: {} {} of {}", tenantId, current, what, limit);
        return new PlanLimitException("Your plan allows " + limit + " " + what + " and you have used " + current
                + ". Upgrade on the Billing page to add more.");
    }
}

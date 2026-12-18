package com.fms.hr_crm.platform.billing;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.fms.hr_crm.platform.billing.SubscriptionStatus.ACTIVE;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.CANCELLED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.EXPIRED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.GRACE_PERIOD;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.PAST_DUE;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.SUSPENDED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.TRIAL;

/** Which subscription status may follow which. Paying always leads back to ACTIVE. */
public final class SubscriptionTransitions {

    private static final Map<SubscriptionStatus, Set<SubscriptionStatus>> ALLOWED = new EnumMap<>(SubscriptionStatus.class);

    static {
        ALLOWED.put(TRIAL, EnumSet.of(ACTIVE, GRACE_PERIOD, CANCELLED, EXPIRED));
        ALLOWED.put(ACTIVE, EnumSet.of(ACTIVE, PAST_DUE, CANCELLED, EXPIRED));
        ALLOWED.put(PAST_DUE, EnumSet.of(ACTIVE, SUSPENDED, CANCELLED, EXPIRED));
        ALLOWED.put(GRACE_PERIOD, EnumSet.of(ACTIVE, SUSPENDED, CANCELLED, EXPIRED));
        ALLOWED.put(SUSPENDED, EnumSet.of(ACTIVE, CANCELLED, EXPIRED));
        ALLOWED.put(CANCELLED, EnumSet.of(ACTIVE, TRIAL, EXPIRED));
        ALLOWED.put(EXPIRED, EnumSet.of(ACTIVE));
    }

    private SubscriptionTransitions() {}

    public static boolean allowed(SubscriptionStatus from, SubscriptionStatus to) {
        return ALLOWED.get(from).contains(to);
    }

    /** Throws {@link IllegalStateException} (a 409) for a move that is not allowed. */
    public static void check(SubscriptionStatus from, SubscriptionStatus to) {
        if (!allowed(from, to)) {
            throw new IllegalStateException("A subscription can't go from " + from + " to " + to);
        }
    }
}

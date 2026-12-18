package com.fms.hr_crm.common.api.platform;

import java.util.UUID;

/** Subscription state, features and limits of a tenant, for modules that enforce them (implemented in platform). */
public interface SubscriptionAccessApi {

    SubscriptionAccess access(UUID tenantId);
}

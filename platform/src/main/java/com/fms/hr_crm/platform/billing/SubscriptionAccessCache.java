package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.common.api.platform.SubscriptionAccess;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Function;

/**
 * Subscription access is checked on every change a tenant user makes; this keeps it for a minute. Changes made here
 * evict at once; the minute only bounds changes made elsewhere (another instance).
 */
@Component
public class SubscriptionAccessCache {

    private final Cache<UUID, SubscriptionAccess> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1))
            .maximumSize(10_000)
            .build();

    public SubscriptionAccess get(UUID tenantId, Function<UUID, SubscriptionAccess> load) {
        return cache.get(tenantId, load);
    }

    public void evict(UUID tenantId) {
        cache.invalidate(tenantId);
    }

    public void clear() {
        cache.invalidateAll();
    }
}

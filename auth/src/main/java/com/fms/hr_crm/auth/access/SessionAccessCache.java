package com.fms.hr_crm.auth.access;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short-lived memory of access decisions per session, so every request doesn't cost several database reads.
 * Entries expire after {@code auth.session-check.cache-seconds} (default 10) and are evicted at once by every
 * change that affects access: session revoked, user or membership status changed, tenant status changed.
 * The app runs as a single instance, so evicting this in-process cache is enough.
 * <p>
 * Evictions happen immediately and again after the surrounding transaction commits, so a request that read the
 * old state while the change was still uncommitted can't keep a stale "allowed" in the cache.
 */
@Component
@Slf4j
public class SessionAccessCache {

    record Decision(boolean allowed, UUID userId, UUID tenantId, Instant checkedAt) {}

    private final Map<UUID, Decision> decisions = new ConcurrentHashMap<>();
    private final long ttlSeconds;
    private final Clock clock;

    @Autowired   // two constructors: this one is Spring's; the other is for tests with a movable clock
    public SessionAccessCache(@Value("${auth.session-check.cache-seconds:10}") long ttlSeconds) {
        this(ttlSeconds, Clock.systemUTC());
    }

    SessionAccessCache(long ttlSeconds, Clock clock) {
        this.ttlSeconds = ttlSeconds;
        this.clock = clock;
    }

    Optional<Boolean> get(UUID sessionId) {
        var decision = decisions.get(sessionId);
        if (decision == null) {
            return Optional.empty();
        }
        if (decision.checkedAt().plusSeconds(ttlSeconds).isBefore(clock.instant())) {
            decisions.remove(sessionId, decision);
            return Optional.empty();
        }
        return Optional.of(decision.allowed());
    }

    void put(UUID sessionId, boolean allowed, UUID userId, UUID tenantId) {
        decisions.put(sessionId, new Decision(allowed, userId, tenantId, clock.instant()));
    }

    public void evictSession(UUID sessionId) {
        nowAndAfterCommit(() -> decisions.remove(sessionId));
    }

    public void evictUser(UUID userId) {
        nowAndAfterCommit(() -> decisions.values().removeIf(d -> userId.equals(d.userId())));
        log.debug("Access cache cleared for user {}", userId);
    }

    public void evictTenant(UUID tenantId) {
        nowAndAfterCommit(() -> decisions.values().removeIf(d -> tenantId.equals(d.tenantId())));
        log.debug("Access cache cleared for tenant {}", tenantId);
    }

    private static void nowAndAfterCommit(Runnable eviction) {
        eviction.run();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    eviction.run();
                }
            });
        }
    }
}

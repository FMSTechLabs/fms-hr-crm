package com.fms.hr_crm.auth.access;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SessionAccessCacheTest {

    private final MovableClock clock = new MovableClock();
    private final SessionAccessCache cache = new SessionAccessCache(10, clock);
    private final UUID session = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();

    @Test
    void remembersADecisionUntilItExpires() {
        cache.put(session, true, user, tenant);
        assertThat(cache.get(session)).contains(true);

        clock.advance(Duration.ofSeconds(11));
        assertThat(cache.get(session)).isEmpty();
    }

    @Test
    void evictSessionForgetsOnlyThatSession() {
        var other = UUID.randomUUID();
        cache.put(session, true, user, tenant);
        cache.put(other, true, user, tenant);

        cache.evictSession(session);

        assertThat(cache.get(session)).isEmpty();
        assertThat(cache.get(other)).contains(true);
    }

    @Test
    void evictUserForgetsEverySessionOfThatUser() {
        var otherUsersSession = UUID.randomUUID();
        cache.put(session, true, user, tenant);
        cache.put(otherUsersSession, true, UUID.randomUUID(), tenant);

        cache.evictUser(user);

        assertThat(cache.get(session)).isEmpty();
        assertThat(cache.get(otherUsersSession)).contains(true);
    }

    @Test
    void evictTenantForgetsEverySessionInThatTenant() {
        var platformSession = UUID.randomUUID();
        cache.put(session, true, user, tenant);
        cache.put(platformSession, true, UUID.randomUUID(), null);

        cache.evictTenant(tenant);

        assertThat(cache.get(session)).isEmpty();
        assertThat(cache.get(platformSession)).contains(true);
    }

    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-12-15T10:00:00Z");

        void advance(Duration duration) { now = now.plus(duration); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}

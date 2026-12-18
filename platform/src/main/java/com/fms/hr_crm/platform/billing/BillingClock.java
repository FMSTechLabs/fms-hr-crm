package com.fms.hr_crm.platform.billing;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * The time billing works in: the server's own zone, like every other platform timestamp (tenants, trials, audit),
 * so dates compare correctly. A separate type, so tests can give a fixed time without touching other modules' Clock.
 */
@Component
public class BillingClock {

    private final Clock clock;

    public BillingClock() {
        this(Clock.systemDefaultZone());
    }

    public BillingClock(Clock clock) {
        this.clock = clock;
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }
}

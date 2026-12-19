package com.fms.hr_crm.notification.outbox;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/** Outbox time, in the server's zone like other stored timestamps; tests give a fixed clock. */
@Component
public class OutboxClock {

    private final Clock clock;

    public OutboxClock() {
        this(Clock.systemDefaultZone());
    }

    public OutboxClock(Clock clock) {
        this.clock = clock;
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}

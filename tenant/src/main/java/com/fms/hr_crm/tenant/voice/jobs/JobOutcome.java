package com.fms.hr_crm.tenant.voice.jobs;

import java.time.Duration;

/**
 * What the worker should do after a handler ran.
 *
 * @param runAgainAfter null when the job is finished; otherwise run it again after this delay without
 *                      counting it as a failed attempt (e.g. waiting for a free concurrency slot)
 */
public record JobOutcome(Duration runAgainAfter, String note) {

    public static JobOutcome done() {
        return new JobOutcome(null, null);
    }

    public static JobOutcome runAgainAfter(Duration delay, String note) {
        return new JobOutcome(delay, note);
    }

    public boolean finished() {
        return runAgainAfter == null;
    }
}

package com.fms.hr_crm.common.api.tenant;

/**
 * What a tenant uses right now: people and teams, and AI calling in the current calendar month (UTC).
 * Storage is not counted yet: no files are stored.
 */
public record TenantUsage(long users, long recruiters, long viewers, long teams, long aiSecondsThisMonth,
                          long aiCallsThisMonth) {

    /** AI minutes this month, rounded up so a started minute counts. */
    public long aiMinutesThisMonth() {
        return (aiSecondsThisMonth + 59) / 60;
    }
}

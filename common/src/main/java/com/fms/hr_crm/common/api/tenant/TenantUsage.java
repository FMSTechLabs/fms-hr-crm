package com.fms.hr_crm.common.api.tenant;

/**
 * What a tenant uses right now: people and teams, AI calling in the current calendar month (UTC), and the bytes of
 * the documents it stores.
 */
public record TenantUsage(long users, long recruiters, long viewers, long teams, long aiSecondsThisMonth,
                          long aiCallsThisMonth, long storageBytes) {

    private static final long MB = 1024L * 1024L;

    /** Stored documents in megabytes, rounded up so a started megabyte counts. */
    public long storageMb() {
        return (storageBytes + MB - 1) / MB;
    }

    /** AI minutes this month, rounded up so a started minute counts. */
    public long aiMinutesThisMonth() {
        return (aiSecondsThisMonth + 59) / 60;
    }
}

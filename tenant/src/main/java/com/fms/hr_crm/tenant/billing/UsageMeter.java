package com.fms.hr_crm.tenant.billing;

import com.fms.hr_crm.common.api.platform.PlanLimits;
import com.fms.hr_crm.common.api.tenant.TenantUsage;

import java.util.ArrayList;
import java.util.List;

/** One line of the usage the customer sees: used, out of what limit, and whether it is close (80% or more). */
public record UsageMeter(String key, String label, long used, Integer limit, Integer percent, boolean warning) {

    static final int WARN_AT_PERCENT = 80;

    static UsageMeter of(String key, String label, long used, Integer limit) {
        Integer percent = limit == null ? null : limit == 0 ? (used > 0 ? 100 : 0) : (int) Math.min(999, used * 100 / limit);
        return new UsageMeter(key, label, used, limit, percent, percent != null && limit > 0 && percent >= WARN_AT_PERCENT);
    }

    /** The meters of a plan's limits. A limit of null is unlimited and shows no warning. */
    public static List<UsageMeter> all(TenantUsage usage, PlanLimits limits) {
        var meters = new ArrayList<UsageMeter>();
        meters.add(of("USERS", "Users", usage.users(), limits.maxUsers()));
        meters.add(of("RECRUITERS", "Sales users (managers and agents)", usage.recruiters(), limits.maxRecruiters()));
        meters.add(of("VIEWERS", "Viewers and finance users", usage.viewers(), limits.maxViewers()));
        meters.add(of("TEAMS", "Teams", usage.teams(), limits.maxTeams()));
        meters.add(of("AI_MINUTES", "AI calling minutes this month", usage.aiMinutesThisMonth(), limits.aiMinutesPerMonth()));
        meters.add(of("AI_CALLS", "AI calls this month", usage.aiCallsThisMonth(), limits.aiCallsPerMonth()));
        var storageLimit = limits.storageLimitMb() == null ? null : (int) Math.min(Integer.MAX_VALUE, limits.storageLimitMb());
        meters.add(of("STORAGE_MB", "Document storage (MB)", usage.storageMb(), storageLimit));
        return meters;
    }
}

package com.fms.hr_crm.common.api.platform;

/** What a tenant's plan allows. Null means unlimited. */
public record PlanLimits(Integer maxUsers, Integer maxRecruiters, Integer maxViewers, Integer maxTeams,
                         Long storageLimitMb, Integer aiMinutesPerMonth, Integer aiCallsPerMonth) {

    public static PlanLimits unlimited() {
        return new PlanLimits(null, null, null, null, null, null, null);
    }
}

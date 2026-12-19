package com.fms.hr_crm.platform.billing.usage;

import com.fms.hr_crm.common.api.platform.PlanLimits;

import java.time.LocalDate;
import java.util.UUID;

/** One tenant's usage on a day, next to its plan's limits, for the platform usage report. */
public record UsageReportRow(UUID tenantId, String tenantName, String planCode, LocalDate date, long users,
                             long recruiters, long viewers, long teams, long aiMinutes, long aiCalls,
                             PlanLimits limits) {
}

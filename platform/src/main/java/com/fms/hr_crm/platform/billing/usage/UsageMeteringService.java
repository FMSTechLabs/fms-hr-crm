package com.fms.hr_crm.platform.billing.usage;

import com.fms.hr_crm.common.api.platform.PlanLimits;
import com.fms.hr_crm.common.api.platform.SubscriptionAccessApi;
import com.fms.hr_crm.common.api.tenant.TenantUsageApi;
import com.fms.hr_crm.platform.billing.BillingClock;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Daily usage metering: asks the tenant module what each tenant uses and keeps one row per tenant per day.
 * Running it again on the same day updates that day's row, so it is safe to repeat.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UsageMeteringService {

    /** Tenants that have a working schema to count. */
    static final EnumSet<TenantStatus> METERED = EnumSet.of(TenantStatus.TRIAL, TenantStatus.ACTIVE, TenantStatus.SUSPENDED);

    private final UsageSnapshotRepository repository;
    private final TenantRepository tenants;
    private final TenantUsageApi usageApi;
    private final SubscriptionAccessApi accessApi;
    private final BillingClock clock;

    /** Records today's usage of every metered tenant; returns how many failed. */
    public int recordAll() {
        int failures = 0;
        var ids = tenants.findIdsByStatusIn(METERED);
        for (var id : ids) {
            try {
                record(id);
            } catch (RuntimeException e) {
                failures++;
                log.error("Usage of tenant {} could not be recorded: {}", id, e.getMessage());
                log.debug("Usage metering failure detail", e);
            }
        }
        log.info("Usage recorded for {} tenants ({} failed)", ids.size() - failures, failures);
        return failures;
    }

    /** Records (or updates) today's usage of one tenant. */
    @Transactional
    public UsageSnapshot record(UUID tenantId) {
        var today = clock.today();
        var usage = usageApi.usage(tenantId);
        var snapshot = repository.findByTenantIdAndSnapshotDate(tenantId, today).orElseGet(() -> {
            var s = new UsageSnapshot();
            s.setTenantId(tenantId);
            s.setSnapshotDate(today);
            return s;
        });
        snapshot.setPlanCode(accessApi.access(tenantId).planCode());
        snapshot.setUsers(usage.users());
        snapshot.setRecruiters(usage.recruiters());
        snapshot.setViewers(usage.viewers());
        snapshot.setTeams(usage.teams());
        snapshot.setAiSecondsMonth(usage.aiSecondsThisMonth());
        snapshot.setAiCallsMonth(usage.aiCallsThisMonth());
        snapshot.setRecordedAt(clock.now());
        return repository.save(snapshot);
    }

    /** Usage of all tenants on a day (the latest recorded day when none is given), with their limits. */
    @Transactional(readOnly = true)
    public List<UsageReportRow> report(LocalDate date) {
        var day = date != null ? date
                : repository.findFirstByOrderBySnapshotDateDesc().map(UsageSnapshot::getSnapshotDate).orElse(null);
        if (day == null) {
            return List.of();
        }
        var rows = repository.findBySnapshotDate(day);
        Map<UUID, Tenant> byId = tenants.findAllById(rows.stream().map(UsageSnapshot::getTenantId).toList()).stream()
                .collect(Collectors.toMap(Tenant::getId, Function.identity()));
        return rows.stream()
                .map(s -> row(s, byId.get(s.getTenantId())))
                .sorted(java.util.Comparator.comparing(UsageReportRow::tenantName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Up to 90 days of one tenant's usage, newest first. */
    @Transactional(readOnly = true)
    public List<UsageReportRow> history(UUID tenantId) {
        var tenant = tenants.findById(tenantId).orElseThrow(() -> new IllegalArgumentException("Tenant not found"));
        return repository.findTop90ByTenantIdOrderBySnapshotDateDesc(tenantId).stream().map(s -> row(s, tenant)).toList();
    }

    private UsageReportRow row(UsageSnapshot s, Tenant tenant) {
        PlanLimits limits = accessApi.access(s.getTenantId()).limits();
        return new UsageReportRow(s.getTenantId(), tenant == null ? "(removed)" : tenant.getName(), s.getPlanCode(),
                s.getSnapshotDate(), s.getUsers(), s.getRecruiters(), s.getViewers(), s.getTeams(),
                (s.getAiSecondsMonth() + 59) / 60, s.getAiCallsMonth(), limits);
    }
}

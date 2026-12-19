package com.fms.hr_crm.tenant.voice.analytics;

import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.campaign.VoiceCampaign;
import com.fms.hr_crm.tenant.voice.campaign.VoiceCampaignRepository;
import com.fms.hr_crm.tenant.voice.compliance.ComplianceService;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Counts the agency's AI calls for a period: how many connected, what the calls found out, by day and by campaign.
 * Days follow the agency's time zone. A person with own or team scope sees the calls on their leads and the calls
 * they placed, as in the call history.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceAnalyticsService {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;
    /** Outcomes that mean a lead is worth a call back from an agent today. */
    static final Set<String> HOT_OUTCOMES = Set.of("HOT", "APPOINTMENT_REQUESTED", "CALLBACK_REQUESTED");
    static final String NOT_CLASSIFIED = "NOT_CLASSIFIED";

    private final VoiceCallRepository calls;
    private final VoiceCampaignRepository campaigns;
    private final RecordAccess recordAccess;
    private final ComplianceService compliance;
    private final Clock clock;

    @Transactional(readOnly = true)
    public VoiceAnalytics summary(TenantUser user, LocalDate from, LocalDate to) {
        var zone = compliance.zone(user.getTenantId());
        var end = to != null ? to : LocalDate.now(clock.withZone(zone));
        var start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("The start date is after the end date");
        }
        if (ChronoUnit.DAYS.between(start, end) >= MAX_DAYS) {
            throw new IllegalArgumentException("The period can cover at most a year");
        }
        var list = visibleCalls(user, start, end, zone);

        var connected = list.stream().filter(c -> c.getStatus() == VoiceCallStatus.COMPLETED).toList();
        long finished = list.stream().filter(c -> c.getStatus().isTerminal()).count();
        long talk = connected.stream().map(VoiceCall::getDurationSec).filter(Objects::nonNull).mapToLong(Integer::longValue).sum();
        long talked = connected.stream().filter(c -> c.getDurationSec() != null).count();
        var cost = list.stream().map(c -> c.getProviderCost() != null ? c.getProviderCost() : c.getEstimatedCost())
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        var currency = list.stream().map(VoiceCall::getCostCurrency).filter(Objects::nonNull).findFirst().orElse(null);
        long hot = connected.stream().filter(c -> c.getOutcome() != null && HOT_OUTCOMES.contains(c.getOutcome())).count();

        var totals = new VoiceAnalytics.Totals(list.size(), finished, connected.size(), percent(connected.size(), finished),
                talked == 0 ? 0 : talk / talked, (talk + 59) / 60, hot, cost, currency);
        log.debug("Voice analytics for {} in tenant {} ({} to {}): {} calls", user.getUserId(), user.getTenantId(), start, end, list.size());
        return new VoiceAnalytics(start, end, zone.getId(), totals,
                counts(list, c -> c.getStatus().name()),
                counts(connected, c -> c.getOutcome() == null || c.getOutcome().isBlank() ? NOT_CLASSIFIED : c.getOutcome()),
                daily(list, start, end, zone), byCampaign(user.getTenantId(), list));
    }

    /** The outcome report: one row per outcome of answered calls, with its share and average talk time. */
    @Transactional(readOnly = true)
    public List<List<Object>> outcomeRows(TenantUser user, LocalDate from, LocalDate to) {
        var zone = compliance.zone(user.getTenantId());
        var list = visibleCalls(user, from, to, zone);
        var rows = new ArrayList<List<Object>>();
        rows.add(List.of("Result", "Calls", "Share %", "Avg talk (s)"));
        var groups = list.stream().filter(c -> c.getStatus().isTerminal()).collect(Collectors.groupingBy(this::resultOf,
                LinkedHashMap::new, Collectors.toList()));
        long total = groups.values().stream().mapToLong(List::size).sum();
        groups.entrySet().stream()
                .sorted(Map.Entry.<String, List<VoiceCall>>comparingByValue(Comparator.comparingInt(List::size)).reversed())
                .forEach(e -> {
                    var avg = (long) e.getValue().stream().map(VoiceCall::getDurationSec).filter(Objects::nonNull)
                            .mapToLong(Integer::longValue).average().orElse(0);
                    rows.add(List.of(words(e.getKey()), (long) e.getValue().size(), percent(e.getValue().size(), total), avg));
                });
        rows.add(List.of("Total", total, total == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(100), ""));
        return rows;
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    /** An answered call is grouped by what it found out; any other finished call by why it did not connect. */
    private String resultOf(VoiceCall c) {
        if (c.getStatus() != VoiceCallStatus.COMPLETED) {
            return c.getStatus().name();
        }
        return c.getOutcome() == null || c.getOutcome().isBlank() ? "ANSWERED_" + NOT_CLASSIFIED : c.getOutcome();
    }

    private List<VoiceCall> visibleCalls(TenantUser user, LocalDate from, LocalDate to, ZoneId zone) {
        var scope = recordAccess.visibleAssignees(user);
        return calls.findAllByTenantIdAndQueuedAtGreaterThanEqualAndQueuedAtLessThan(user.getTenantId(),
                        from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant()).stream()
                .filter(c -> scope.map(ids -> (c.getLeadAgentId() != null && ids.contains(c.getLeadAgentId()))
                                || user.getUserId().equals(c.getInitiatedByUserId()))
                        .orElse(true))
                .toList();
    }

    private static List<VoiceAnalytics.Count> counts(List<VoiceCall> list, Function<VoiceCall, String> key) {
        return list.stream().collect(Collectors.groupingBy(key, Collectors.counting())).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(e -> new VoiceAnalytics.Count(e.getKey(), e.getValue())).toList();
    }

    private static List<VoiceAnalytics.Day> daily(List<VoiceCall> list, LocalDate start, LocalDate end, ZoneId zone) {
        var byDay = list.stream().collect(Collectors.groupingBy(c -> c.getQueuedAt().atZone(zone).toLocalDate()));
        var days = new ArrayList<VoiceAnalytics.Day>();
        for (var d = start; !d.isAfter(end); d = d.plusDays(1)) {
            var mine = byDay.getOrDefault(d, List.of());
            days.add(new VoiceAnalytics.Day(d, mine.size(), mine.stream().filter(c -> c.getStatus() == VoiceCallStatus.COMPLETED).count()));
        }
        return days;
    }

    private List<VoiceAnalytics.CampaignRow> byCampaign(UUID tenantId, List<VoiceCall> list) {
        var grouped = list.stream().filter(c -> c.getCampaignId() != null).collect(Collectors.groupingBy(VoiceCall::getCampaignId));
        if (grouped.isEmpty()) {
            return List.of();
        }
        var names = campaigns.findAllById(grouped.keySet()).stream().filter(c -> tenantId.equals(c.getTenantId()))
                .collect(Collectors.toMap(VoiceCampaign::getId, VoiceCampaign::getName));
        return grouped.entrySet().stream()
                .map(e -> new VoiceAnalytics.CampaignRow(e.getKey(), names.getOrDefault(e.getKey(), "Deleted campaign"), e.getValue().size(),
                        e.getValue().stream().filter(c -> c.getStatus() == VoiceCallStatus.COMPLETED).count()))
                .sorted(Comparator.comparingLong(VoiceAnalytics.CampaignRow::calls).reversed())
                .toList();
    }

    private static BigDecimal percent(long part, long whole) {
        return whole == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(part * 100.0 / whole).setScale(1, RoundingMode.HALF_UP);
    }

    private static String words(String key) {
        var s = key.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}

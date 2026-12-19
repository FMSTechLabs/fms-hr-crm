package com.fms.hr_crm.tenant.reports;

import com.fms.hr_crm.tenant.model.entity.Deal;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.AppointmentStatus;
import com.fms.hr_crm.tenant.model.enums.DealStatus;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.model.enums.TaskStatus;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.AppointmentRepository;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.DealRepository;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.TaskRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Builds the agency's reports from its own records, limited to what the person may see (own, team or all records).
 * Periods are whole days, both ends included, at most a year; the default is the last 30 days.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReportService {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;

    private final LeadRepository leads;
    private final DealRepository deals;
    private final ClientRepository clients;
    private final AppointmentRepository appointments;
    private final TaskRepository tasks;
    private final VoiceCallRepository calls;
    private final TenantUserRepository users;
    private final RecordAccess recordAccess;
    private final com.fms.hr_crm.tenant.voice.analytics.VoiceAnalyticsService voiceAnalytics;

    @Transactional(readOnly = true)
    public ReportTable run(TenantUser user, ReportType type, LocalDate from, LocalDate to) {
        var end = to != null ? to : LocalDate.now();
        var start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("The start date is after the end date");
        }
        if (ChronoUnit.DAYS.between(start, end) >= MAX_DAYS) {
            throw new IllegalArgumentException("A report can cover at most a year");
        }
        var period = new Period(start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        var scope = recordAccess.visibleAssignees(user);
        var table = switch (type) {
            case PIPELINE -> pipeline(user, scope, period);
            case LEAD_SOURCES -> sources(user, scope, period);
            case DEALS -> deals(user, scope, period);
            case AGENT_ACTIVITY -> activity(user, scope, period);
            case AI_CALL_OUTCOMES -> voiceAnalytics.outcomeRows(user, start, end);
        };
        log.info("Report {} for {} in tenant {} ({} to {}): {} rows", type, user.getEmail(), user.getTenantId(), start, end,
                table.size() - 1);
        return new ReportTable(type.name(), type.title(), type.description(), start, end,
                table.get(0).stream().map(Object::toString).toList(), table.subList(1, table.size()));
    }

    private record Period(LocalDateTime from, LocalDateTime until) {
        boolean contains(LocalDateTime at) {
            return at != null && !at.isBefore(from) && at.isBefore(until);
        }
    }

    // ── reports ────────────────────────────────────────────────────────────────

    private List<List<Object>> pipeline(TenantUser user, Optional<Set<UUID>> scope, Period period) {
        var added = visibleLeads(user, scope).stream().filter(l -> period.contains(l.getCreatedAt())).toList();
        var rows = table("Status", "Leads", "Share %");
        for (var status : LeadStatus.values()) {
            long n = added.stream().filter(l -> l.getStatus() == status).count();
            rows.add(row(words(status), n, percent(n, added.size())));
        }
        rows.add(row("Total", (long) added.size(), added.isEmpty() ? BigDecimal.ZERO : BigDecimal.valueOf(100)));
        return rows;
    }

    private List<List<Object>> sources(TenantUser user, Optional<Set<UUID>> scope, Period period) {
        var bySource = visibleLeads(user, scope).stream().filter(l -> period.contains(l.getCreatedAt()))
                .collect(Collectors.groupingBy(l -> l.getSource() == null || l.getSource().isBlank() ? "Unknown" : l.getSource().strip(),
                        LinkedHashMap::new, Collectors.toList()));
        var rows = table("Source", "Leads", "Won", "Conversion %");
        bySource.entrySet().stream()
                .sorted(Map.Entry.<String, List<Lead>>comparingByValue(Comparator.comparingInt(List::size)).reversed())
                .forEach(e -> {
                    long won = e.getValue().stream().filter(l -> l.getStatus() == LeadStatus.CLOSED_WON).count();
                    rows.add(row(e.getKey(), (long) e.getValue().size(), won, percent(won, e.getValue().size())));
                });
        return rows;
    }

    private List<List<Object>> deals(TenantUser user, Optional<Set<UUID>> scope, Period period) {
        var visible = deals.findAllByTenantId(user.getTenantId()).stream()
                .filter(d -> scope.map(ids -> ids.contains(d.getAgentId())).orElse(true)).toList();
        var rows = table("Agent", "Open", "Under contract", "Won", "Lost", "Won value", "Commission");
        long[] totals = new long[4];
        BigDecimal[] money = {BigDecimal.ZERO, BigDecimal.ZERO};
        for (var agent : agents(user, scope, visible.stream().map(Deal::getAgentId).toList())) {
            var mine = visible.stream().filter(d -> agent.getKey().equals(d.getAgentId())).toList();
            long open = count(mine, d -> d.getStatus() == DealStatus.OPEN && period.contains(d.getCreatedAt()));
            long contract = count(mine, d -> d.getStatus() == DealStatus.UNDER_CONTRACT && period.contains(d.getCreatedAt()));
            var won = mine.stream().filter(d -> d.getStatus() == DealStatus.CLOSED_WON && period.contains(closed(d))).toList();
            long lost = count(mine, d -> d.getStatus() == DealStatus.CLOSED_LOST && period.contains(closed(d)));
            var value = sum(won.stream().map(Deal::getSalePrice).toList());
            var commission = sum(won.stream().map(Deal::getCommission).toList());
            if (open + contract + won.size() + lost == 0) {
                continue;
            }
            rows.add(row(agent.getValue(), open, contract, (long) won.size(), lost, value, commission));
            totals[0] += open;
            totals[1] += contract;
            totals[2] += won.size();
            totals[3] += lost;
            money[0] = money[0].add(value);
            money[1] = money[1].add(commission);
        }
        rows.add(row("Total", totals[0], totals[1], totals[2], totals[3], money[0], money[1]));
        return rows;
    }

    private List<List<Object>> activity(TenantUser user, Optional<Set<UUID>> scope, Period period) {
        var tenantId = user.getTenantId();
        var leadList = visibleLeads(user, scope).stream().filter(l -> period.contains(l.getCreatedAt())).toList();
        var clientList = clients.findAllByTenantId(tenantId).stream().filter(c -> period.contains(c.getCreatedAt())).toList();
        var visits = appointments.findAllByTenantId(tenantId).stream().filter(a -> period.contains(a.getScheduledAt())).toList();
        var taskList = tasks.findAllByTenantId(tenantId).stream()
                .filter(t -> t.getStatus() == TaskStatus.DONE && period.contains(t.getUpdatedAt() != null ? t.getUpdatedAt() : t.getCreatedAt()))
                .toList();
        var callList = calls.findAllByTenantIdAndQueuedAtGreaterThanEqualAndQueuedAtLessThan(tenantId,
                period.from().atZone(ZoneId.systemDefault()).toInstant(), period.until().atZone(ZoneId.systemDefault()).toInstant());

        var rows = table("Agent", "Leads", "Clients", "Appointments", "Completed", "Tasks done", "AI calls");
        for (var agent : agents(user, scope, List.of())) {
            var id = agent.getKey();
            rows.add(row(agent.getValue(),
                    count(leadList, l -> id.equals(l.getAssignedAgentId())),
                    count(clientList, c -> id.equals(c.getAssignedAgentId())),
                    count(visits, a -> id.equals(a.getAgentId())),
                    count(visits, a -> id.equals(a.getAgentId()) && a.getStatus() == AppointmentStatus.COMPLETED),
                    count(taskList, t -> id.equals(t.getAssignedToId())),
                    count(callList, c -> id.equals(c.getInitiatedByUserId()))));
        }
        return rows;
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private List<Lead> visibleLeads(TenantUser user, Optional<Set<UUID>> scope) {
        return scope.map(ids -> leads.findAllByTenantIdAndAssignedAgentIdIn(user.getTenantId(), ids))
                .orElseGet(() -> leads.findAllByTenantId(user.getTenantId()));
    }

    /**
     * The colleagues a report has a row for, by sign-in id with their names, sorted by name: everyone the person may
     * see who still has a profile, plus anyone else who appears in {@code alsoIds} (e.g. a deal's agent who left).
     */
    private List<Map.Entry<UUID, String>> agents(TenantUser user, Optional<Set<UUID>> scope, List<UUID> alsoIds) {
        var names = new LinkedHashMap<UUID, String>();
        for (var u : users.findAllByTenantIdAndStatusNot(user.getTenantId(), UserStatus.DELETED)) {
            if (u.getAuthUserId() != null && scope.map(ids -> ids.contains(u.getAuthUserId())).orElse(true)) {
                names.put(u.getAuthUserId(), (nz(u.getFirstName()) + " " + nz(u.getLastName())).strip());
            }
        }
        alsoIds.stream().filter(Objects::nonNull).forEach(id -> names.putIfAbsent(id, "Former colleague"));
        return names.entrySet().stream().sorted(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static List<List<Object>> table(String... columns) {
        var rows = new ArrayList<List<Object>>();
        rows.add(List.of((Object[]) columns));
        return rows;
    }

    private static List<Object> row(Object... values) {
        return List.of(values);
    }

    private static <T> long count(List<T> items, Predicate<T> test) {
        return items.stream().filter(test).count();
    }

    private static BigDecimal sum(List<BigDecimal> values) {
        return values.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal percent(long part, long whole) {
        return whole == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(part * 100).divide(BigDecimal.valueOf(whole), 1, RoundingMode.HALF_UP);
    }

    private static LocalDateTime closed(Deal d) {
        return d.getClosedAt() != null ? d.getClosedAt() : d.getUpdatedAt();
    }

    private static String words(Enum<?> value) {
        var text = value.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}

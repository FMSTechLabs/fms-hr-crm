package com.fms.hr_crm.tenant.voice.compliance;

import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.repository.CompanySettingsRepository;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.service.calls.PhoneNumberNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Who may be called and when: the agency's do-not-call list and its calling hours. Checked when a call is requested
 * and again just before dialling, because a number can be blocked or the window can close while a call waits.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ComplianceService {

    static final int MAX_RETENTION_DAYS = 3650;
    private static final List<String> DAY_CODES = List.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");

    private final SuppressedNumberRepository suppressed;
    private final CallingRulesRepository rules;
    private final CompanySettingsRepository companySettings;
    private final PhoneNumberNormalizer phones;
    private final ComplianceProperties properties;
    private final TenantAuditRecorder audit;
    private final Clock clock;

    /** Why a call to this number may not be placed at {@code at}; empty when it may. */
    @Transactional(readOnly = true)
    public Optional<String> blockReason(UUID tenantId, String phoneE164, Instant at) {
        if (phoneE164 != null && suppressed.existsByTenantIdAndPhoneE164(tenantId, phoneE164)) {
            return Optional.of("This number is on the do-not-call list");
        }
        var window = window(tenantId);
        if (!window.allows(at)) {
            return Optional.of("AI calls are allowed " + window.describe());
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public CallingWindow window(UUID tenantId) {
        var saved = rules.findByTenantId(tenantId).orElse(null);
        var zone = zone(tenantId);
        if (saved == null) {
            return new CallingWindow(properties.defaultWindowStart(), properties.defaultWindowEnd(), null, zone);
        }
        return new CallingWindow(LocalTime.parse(saved.getWindowStart()), LocalTime.parse(saved.getWindowEnd()),
                days(saved.getCallingDays()), zone);
    }

    /** Puts a number on the list; a number already there keeps its first reason. */
    @Transactional
    public void suppress(UUID tenantId, String phoneE164, SuppressionReason reason, UUID callId, UUID userId, String note) {
        if (phoneE164 == null || suppressed.existsByTenantIdAndPhoneE164(tenantId, phoneE164)) {
            return;
        }
        suppressed.save(SuppressedNumber.builder().tenantId(tenantId).phoneE164(phoneE164).reason(reason)
                .note(trim(note, 500)).sourceCallId(callId).addedBy(userId).createdAt(clock.instant()).build());
        log.info("A number was added to the do-not-call list of tenant {} ({})", tenantId, reason);
    }

    @Transactional(readOnly = true)
    public List<SuppressedNumberView> listSuppressed(UUID tenantId) {
        return suppressed.findAllByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(SuppressedNumberView::from).toList();
    }

    @Transactional
    public SuppressedNumberView addSuppressed(TenantUser user, String phone, SuppressionReason reason, String note) {
        var e164 = phones.toE164(phone).orElseThrow(() -> new IllegalArgumentException("Enter a valid phone number"));
        var tenantId = user.getTenantId();
        if (suppressed.existsByTenantIdAndPhoneE164(tenantId, e164)) {
            throw new IllegalArgumentException("This number is already on the do-not-call list");
        }
        var effective = reason == null ? SuppressionReason.MANUAL : reason;
        try {
            var saved = suppressed.saveAndFlush(SuppressedNumber.builder().tenantId(tenantId).phoneE164(e164)
                    .reason(effective).note(trim(note, 500)).addedBy(user.getUserId()).createdAt(clock.instant()).build());
            audit.record(tenantId, "DNC_NUMBER_ADDED", "A number was added to the do-not-call list (" + effective + ")");
            return SuppressedNumberView.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw new IllegalArgumentException("This number is already on the do-not-call list");
        }
    }

    @Transactional
    public void removeSuppressed(TenantUser user, UUID id) {
        var number = suppressed.findByIdAndTenantId(id, user.getTenantId())
                .orElseThrow(() -> new VoiceResourceNotFoundException("Do-not-call entry", id));
        suppressed.delete(number);
        audit.record(user.getTenantId(), "DNC_NUMBER_REMOVED", "A number was removed from the do-not-call list ("
                + number.getReason() + ")");
        log.info("Do-not-call entry {} removed in tenant {} by {}", id, user.getTenantId(), user.getUserId());
    }

    @Transactional(readOnly = true)
    public CallingRulesView rules(UUID tenantId) {
        var saved = rules.findByTenantId(tenantId).orElse(null);
        var window = window(tenantId);
        return new CallingRulesView(hhmm(window.start()), hhmm(window.end()),
                window.days().stream().sorted().map(d -> DAY_CODES.get(d.getValue() - 1)).toList(),
                saved == null ? null : saved.getRecordingRetentionDays(),
                saved == null ? null : saved.getTranscriptRetentionDays(),
                window.zone().getId(), saved != null, window.describe());
    }

    @Transactional
    public CallingRulesView saveRules(TenantUser user, CallingRulesView request) {
        var start = time(request.windowStart());
        var end = time(request.windowEnd());
        var days = request.callingDays() == null ? List.<String>of() : request.callingDays();
        if (days.isEmpty()) {
            throw new IllegalArgumentException("Pick at least one calling day");
        }
        var dayCodes = days(String.join(",", days));
        retention(request.recordingRetentionDays());
        retention(request.transcriptRetentionDays());
        var tenantId = user.getTenantId();
        var entity = rules.findByTenantId(tenantId).orElseGet(() -> CallingRules.builder().tenantId(tenantId).build());
        entity.setWindowStart(hhmm(start));
        entity.setWindowEnd(hhmm(end));
        entity.setCallingDays(dayCodes.stream().sorted().map(d -> DAY_CODES.get(d.getValue() - 1)).collect(Collectors.joining(",")));
        entity.setRecordingRetentionDays(request.recordingRetentionDays());
        entity.setTranscriptRetentionDays(request.transcriptRetentionDays());
        rules.save(entity);
        audit.record(tenantId, "CALLING_RULES_UPDATED", "Calling hours " + entity.getWindowStart() + "-" + entity.getWindowEnd()
                + " on " + entity.getCallingDays());
        log.info("Calling rules of tenant {} updated by {}", tenantId, user.getUserId());
        return rules(tenantId);
    }

    /** The agency's time zone from its company settings; UTC when unset or unknown. */
    public ZoneId zone(UUID tenantId) {
        var name = companySettings.findByTenantId(tenantId).map(s -> s.getTimezone()).orElse(null);
        if (name == null || name.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(name);
        } catch (RuntimeException e) {
            log.warn("Tenant {} has an unknown time zone '{}'; calling hours use UTC", tenantId, name);
            return ZoneOffset.UTC;
        }
    }

    private static Set<DayOfWeek> days(String codes) {
        var result = EnumSet.noneOf(DayOfWeek.class);
        Arrays.stream(codes.split(",")).map(c -> c.strip().toUpperCase(Locale.ROOT)).filter(c -> !c.isEmpty()).forEach(c -> {
            int index = DAY_CODES.indexOf(c.length() > 3 ? c.substring(0, 3) : c);
            if (index < 0) {
                throw new IllegalArgumentException("Unknown day '" + c + "'");
            }
            result.add(DayOfWeek.of(index + 1));
        });
        return result;
    }

    private static LocalTime time(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Enter the calling hours as HH:mm");
        }
        try {
            return LocalTime.parse(value.strip()).withSecond(0).withNano(0);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Enter the calling hours as HH:mm");
        }
    }

    private static void retention(Integer days) {
        if (days != null && (days < 1 || days > MAX_RETENTION_DAYS)) {
            throw new IllegalArgumentException("Keep recordings and transcripts for 1 to " + MAX_RETENTION_DAYS
                    + " days, or leave it empty to keep them");
        }
    }

    private static String hhmm(LocalTime time) {
        return String.format("%02d:%02d", time.getHour(), time.getMinute());
    }

    private static String trim(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        var v = value.strip();
        return v.length() > max ? v.substring(0, max) : v;
    }
}

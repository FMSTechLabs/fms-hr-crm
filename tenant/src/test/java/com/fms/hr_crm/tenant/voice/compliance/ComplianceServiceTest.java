package com.fms.hr_crm.tenant.voice.compliance;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.model.entity.CompanySettings;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.repository.CompanySettingsRepository;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.service.calls.PhoneNumberNormalizer;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ComplianceServiceTest {

    private final SuppressedNumberRepository suppressed = mock(SuppressedNumberRepository.class);
    private final CallingRulesRepository rules = mock(CallingRulesRepository.class);
    private final CompanySettingsRepository settings = mock(CompanySettingsRepository.class);
    private final TenantAuditRecorder audit = mock(TenantAuditRecorder.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T05:00:00Z"), ZoneOffset.UTC);
    private final ComplianceService service = new ComplianceService(suppressed, rules, settings, new PhoneNumberNormalizer(),
            new ComplianceProperties(LocalTime.of(9, 0), LocalTime.of(21, 0), null), audit, clock);
    private final UUID tenant = UUID.randomUUID();
    private final TenantUser admin = new TenantUser(UUID.randomUUID(), "a@x.local", "TENANT_ADMIN", tenant, "TENANT",
            new TenantAccess(EnumSet.of(Permission.AI_SETTINGS_MANAGE), DataScope.ALL, null, null));

    @Test
    void blockedNumbersAndHoursOutsideTheAgencysWindowAreRefused() {
        when(settings.findByTenantId(tenant)).thenReturn(Optional.of(CompanySettings.builder().timezone("Asia/Kolkata").build()));
        when(suppressed.existsByTenantIdAndPhoneE164(tenant, "+919876543210")).thenReturn(true);

        assertThat(service.blockReason(tenant, "+919876543210", clock.instant())).contains("This number is on the do-not-call list");
        assertThat(service.blockReason(tenant, "+919876543211", clock.instant())).isEmpty(); // 10:30 IST
        assertThat(service.blockReason(tenant, "+919876543211", Instant.parse("2026-12-19T16:00:00Z")))
                .hasValueSatisfying(r -> assertThat(r).startsWith("AI calls are allowed between 9:00 AM and 9:00 PM"));
    }

    @Test
    void savedRulesAreValidatedAndUsed() {
        when(rules.findByTenantId(tenant)).thenReturn(Optional.empty());
        var view = service.rules(tenant);
        assertThat(view.saved()).isFalse();
        assertThat(view.windowStart()).isEqualTo("09:00");
        assertThat(view.callingDays()).hasSize(7);
        assertThat(view.timeZone()).isEqualTo("Z");

        assertThatThrownBy(() -> service.saveRules(admin, new CallingRulesView("9am", "21:00", List.of("MON"), null, null, null, false, null)))
                .hasMessageContaining("HH:mm");
        assertThatThrownBy(() -> service.saveRules(admin, new CallingRulesView("09:00", "21:00", List.of(), null, null, null, false, null)))
                .hasMessageContaining("at least one");
        assertThatThrownBy(() -> service.saveRules(admin, new CallingRulesView("09:00", "21:00", List.of("FUNDAY"), null, null, null, false, null)))
                .hasMessageContaining("Unknown day");
        assertThatThrownBy(() -> service.saveRules(admin, new CallingRulesView("09:00", "21:00", List.of("MON"), 0, null, null, false, null)))
                .hasMessageContaining("1 to");

        when(rules.save(any())).thenAnswer(i -> {
            when(rules.findByTenantId(tenant)).thenReturn(Optional.of(i.getArgument(0)));
            return i.getArgument(0);
        });
        var saved = service.saveRules(admin, new CallingRulesView("10:00", "19:30", List.of("sat", "MONDAY"), 90, 30, null, false, null));
        assertThat(saved.saved()).isTrue();
        assertThat(saved.callingDays()).containsExactly("MON", "SAT");
        assertThat(saved.windowEnd()).isEqualTo("19:30");
        assertThat(saved.recordingRetentionDays()).isEqualTo(90);
        verify(audit).record(eq(tenant), eq("CALLING_RULES_UPDATED"), contains("MON,SAT"));
        assertThat(service.window(tenant).allows(Instant.parse("2026-12-19T09:00:00Z"))).isFalse(); // Sat, before 10:00
        assertThat(service.window(tenant).allows(Instant.parse("2026-12-19T11:00:00Z"))).isTrue();
        assertThat(service.window(tenant).allows(Instant.parse("2026-12-18T11:00:00Z"))).isFalse(); // Friday
    }

    private static String contains(String s) {
        return org.mockito.ArgumentMatchers.contains(s);
    }

    @Test
    void theDoNotCallListIsManaged() {
        when(suppressed.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var added = service.addSuppressed(admin, "98765 43210", null, "  asked by email ");
        assertThat(added.phone()).isEqualTo("+919876543210");
        assertThat(added.reason()).isEqualTo(SuppressionReason.MANUAL);
        assertThat(added.note()).isEqualTo("asked by email");
        verify(audit).record(eq(tenant), eq("DNC_NUMBER_ADDED"), anyString());

        assertThatThrownBy(() -> service.addSuppressed(admin, "12", null, null)).hasMessageContaining("valid phone");
        when(suppressed.existsByTenantIdAndPhoneE164(tenant, "+919876543210")).thenReturn(true);
        assertThatThrownBy(() -> service.addSuppressed(admin, "+91 98765 43210", null, null)).hasMessageContaining("already");

        service.suppress(tenant, "+919876543210", SuppressionReason.OPT_OUT, UUID.randomUUID(), null, null);
        service.suppress(tenant, null, SuppressionReason.OPT_OUT, null, null, null);
        service.suppress(tenant, "+919876543299", SuppressionReason.OPT_OUT, UUID.randomUUID(), null, "x");
        verify(suppressed, times(1)).save(any());

        var entry = SuppressedNumber.builder().id(UUID.randomUUID()).tenantId(tenant).phoneE164("+91").reason(SuppressionReason.DND).build();
        when(suppressed.findByIdAndTenantId(entry.getId(), tenant)).thenReturn(Optional.of(entry));
        when(suppressed.findAllByTenantIdOrderByCreatedAtDesc(tenant)).thenReturn(List.of(entry));
        assertThat(service.listSuppressed(tenant)).hasSize(1);
        service.removeSuppressed(admin, entry.getId());
        verify(suppressed).delete(entry);
        assertThatThrownBy(() -> service.removeSuppressed(admin, UUID.randomUUID())).isInstanceOf(VoiceResourceNotFoundException.class);
    }
}

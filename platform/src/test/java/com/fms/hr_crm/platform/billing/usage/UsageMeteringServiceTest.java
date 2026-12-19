package com.fms.hr_crm.platform.billing.usage;

import com.fms.hr_crm.common.api.platform.PlanLimits;
import com.fms.hr_crm.common.api.platform.SubscriptionAccess;
import com.fms.hr_crm.common.api.platform.SubscriptionAccessApi;
import com.fms.hr_crm.common.api.tenant.TenantUsage;
import com.fms.hr_crm.common.api.tenant.TenantUsageApi;
import com.fms.hr_crm.platform.billing.BillingClock;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UsageMeteringServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 3, 10);
    private final UsageSnapshotRepository repository = mock(UsageSnapshotRepository.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final TenantUsageApi usageApi = mock(TenantUsageApi.class);
    private final SubscriptionAccessApi accessApi = mock(SubscriptionAccessApi.class);
    private final UsageMeteringService service = new UsageMeteringService(repository, tenants, usageApi, accessApi,
            new BillingClock(Clock.fixed(TODAY.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault())));
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(usageApi.usage(tenantId)).thenReturn(new TenantUsage(4, 2, 1, 1, 61, 3, 0));
        when(accessApi.access(any())).thenReturn(new SubscriptionAccess("ACTIVE", "STARTER", true, null, Set.of(),
                PlanLimits.unlimited()));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var tenant = new Tenant();
        tenant.setId(tenantId);
        tenant.setName("Acme");
        when(tenants.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(tenants.findAllById(any())).thenReturn(List.of(tenant));
    }

    @Test
    void recordingTwiceADayUpdatesTheSameRow() {
        when(repository.findByTenantIdAndSnapshotDate(tenantId, TODAY)).thenReturn(Optional.empty());
        var first = service.record(tenantId);
        assertThat(first.getSnapshotDate()).isEqualTo(TODAY);
        assertThat(first.getUsers()).isEqualTo(4);
        assertThat(first.getPlanCode()).isEqualTo("STARTER");

        when(repository.findByTenantIdAndSnapshotDate(tenantId, TODAY)).thenReturn(Optional.of(first));
        assertThat(service.record(tenantId)).isSameAs(first);
    }

    @Test
    void oneFailingTenantDoesNotStopTheOthers() {
        var broken = UUID.randomUUID();
        when(tenants.findIdsByStatusIn(UsageMeteringService.METERED)).thenReturn(List.of(broken, tenantId));
        when(usageApi.usage(broken)).thenThrow(new IllegalStateException("schema missing"));
        when(repository.findByTenantIdAndSnapshotDate(any(), any())).thenReturn(Optional.empty());
        assertThat(service.recordAll()).isEqualTo(1);
    }

    @Test
    void reportUsesTheLatestDayAndRoundsMinutesUp() {
        assertThat(service.report(null)).isEmpty();
        var s = new UsageSnapshot();
        s.setTenantId(tenantId);
        s.setSnapshotDate(TODAY);
        s.setAiSecondsMonth(61);
        when(repository.findFirstByOrderBySnapshotDateDesc()).thenReturn(Optional.of(s));
        when(repository.findBySnapshotDate(TODAY)).thenReturn(List.of(s));
        var rows = service.report(null);
        assertThat(rows).singleElement().satisfies(r -> {
            assertThat(r.tenantName()).isEqualTo("Acme");
            assertThat(r.aiMinutes()).isEqualTo(2);
        });
        when(repository.findTop90ByTenantIdOrderBySnapshotDateDesc(tenantId)).thenReturn(List.of(s));
        assertThat(service.history(tenantId)).hasSize(1);
        assertThatThrownBy(() -> service.history(UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
    }
}

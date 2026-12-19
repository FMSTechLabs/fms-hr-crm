package com.fms.hr_crm.tenant.billing;

import com.fms.hr_crm.common.api.platform.PlanLimits;
import com.fms.hr_crm.common.api.platform.SubscriptionAccess;
import com.fms.hr_crm.common.api.platform.SubscriptionAccessApi;
import com.fms.hr_crm.common.api.tenant.TenantUsage;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanGuardTest {

    private final SubscriptionAccessApi access = mock(SubscriptionAccessApi.class);
    private final TenantUsageService usage = mock(TenantUsageService.class);
    private final PlanGuard guard = new PlanGuard(access, usage);
    private final UUID tenant = UUID.randomUUID();

    private void plan(Set<String> features, PlanLimits limits) {
        when(access.access(tenant)).thenReturn(new SubscriptionAccess("ACTIVE", "X", true, null, features, limits));
    }

    private void using(long users, long teams, long aiSeconds, long aiCalls) {
        when(usage.usage(tenant)).thenReturn(new TenantUsage(users, 0, 0, teams, aiSeconds, aiCalls, 0));
    }

    private static PlanLimits limits(Integer users, Integer teams, Integer aiMinutes, Integer aiCalls) {
        return new PlanLimits(users, null, null, teams, null, aiMinutes, aiCalls);
    }

    @Test
    void featuresMustBeInThePlan() {
        plan(Set.of(), PlanLimits.unlimited());
        assertThatThrownBy(() -> guard.requireFeature(tenant, PlanGuard.CUSTOM_ROLES, "Custom roles"))
                .isInstanceOf(PlanLimitException.class).hasMessageContaining("Custom roles is not included");
        plan(Set.of(PlanGuard.CUSTOM_ROLES), PlanLimits.unlimited());
        assertThatCode(() -> guard.requireFeature(tenant, PlanGuard.CUSTOM_ROLES, "Custom roles")).doesNotThrowAnyException();
    }

    @Test
    void teamAndUserLimitsBlockOnlyAddingMore() {
        plan(Set.of(), limits(5, 1, null, null));
        using(4, 0, 0, 0);
        assertThatCode(() -> guard.assertCanAddTeam(tenant)).doesNotThrowAnyException();
        assertThatCode(() -> guard.assertCanAddUser(tenant)).doesNotThrowAnyException();
        using(5, 1, 0, 0);
        assertThatThrownBy(() -> guard.assertCanAddTeam(tenant)).hasMessageContaining("allows 1 teams");
        assertThatThrownBy(() -> guard.assertCanAddUser(tenant)).hasMessageContaining("allows 5 users");
        plan(Set.of(), PlanLimits.unlimited());
        assertThatCode(() -> guard.assertCanAddTeam(tenant)).doesNotThrowAnyException();
    }

    @Test
    void aiCallsNeedTheFeatureAndQuotaLeft() {
        plan(Set.of(), PlanLimits.unlimited());
        using(1, 0, 0, 0);
        assertThatThrownBy(() -> guard.assertCanStartAiCall(tenant)).hasMessageContaining("AI calling is not included");
        plan(Set.of(PlanGuard.AI_CALLING), limits(null, null, 10, 3));
        assertThatCode(() -> guard.assertCanStartAiCall(tenant)).doesNotThrowAnyException();
        using(1, 0, 541, 0);
        assertThatThrownBy(() -> guard.assertCanStartAiCall(tenant)).hasMessageContaining("AI minutes");
        using(1, 0, 0, 3);
        assertThatThrownBy(() -> guard.assertCanStartAiCall(tenant)).hasMessageContaining("AI calls");
    }

    @Test
    void metersWarnFromEightyPercent() {
        var meters = UsageMeter.all(new TenantUsage(4, 4, 0, 1, 0, 0, 0), limits(5, null, 0, null));
        assertThat(meters.get(0).percent()).isEqualTo(80);
        assertThat(meters.get(0).warning()).isTrue();
        assertThat(meters.get(3).limit()).isNull();
        assertThat(meters.get(3).warning()).isFalse();
        assertThat(meters.get(4).percent()).isZero();
    }

    @Test
    void storageCountsTowardThePlansLimit() {
        plan(Set.of(), new PlanLimits(null, null, null, null, 1L, null, null));
        when(usage.usage(tenant)).thenReturn(new TenantUsage(0, 0, 0, 0, 0, 0, 1024L * 1024L - 10));
        guard.assertCanStore(tenant, 10);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> guard.assertCanStore(tenant, 11))
                .isInstanceOf(PlanLimitException.class).hasMessageContaining("MB of document storage");
        plan(Set.of(), PlanLimits.unlimited());
        guard.assertCanStore(tenant, Long.MAX_VALUE / 2);
        var meters = UsageMeter.all(new TenantUsage(0, 0, 0, 0, 0, 0, 3L * 1024 * 1024), new PlanLimits(null, null, null, null, 2L, null, null));
        org.assertj.core.api.Assertions.assertThat(meters.get(6).key()).isEqualTo("STORAGE_MB");
        org.assertj.core.api.Assertions.assertThat(meters.get(6).used()).isEqualTo(3);
        org.assertj.core.api.Assertions.assertThat(meters.get(6).warning()).isTrue();
    }
}

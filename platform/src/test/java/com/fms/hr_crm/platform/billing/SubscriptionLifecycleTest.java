package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.plan.TestPlans;
import com.fms.hr_crm.platform.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static com.fms.hr_crm.platform.billing.BillingFixtures.CLOCK;
import static com.fms.hr_crm.platform.billing.BillingFixtures.NOW;
import static com.fms.hr_crm.platform.billing.BillingFixtures.invoice;
import static com.fms.hr_crm.platform.billing.BillingFixtures.subscription;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionLifecycleTest {

    private final SubscriptionRepository repository = mock(SubscriptionRepository.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final BillingSettingsService settings = mock(BillingSettingsService.class);
    private final BillingNotices notices = mock(BillingNotices.class);
    private final SubscriptionAccessCache cache = mock(SubscriptionAccessCache.class);
    private final SubscriptionLifecycle lifecycle = new SubscriptionLifecycle(repository, tenants,
            TestPlans.catalogue(TestPlans.starter(), TestPlans.professional()), payments, settings, notices, cache,
            mock(ApplicationEventPublisher.class), CLOCK);

    private final UUID tenantId = UUID.randomUUID();
    private final Tenant tenant = new Tenant();

    @BeforeEach
    void setUp() {
        tenant.setId(tenantId);
        tenant.setPlan("STARTER");
        tenant.setStatus(TenantStatus.TRIAL);
        tenant.setAdminEmail("o@x");
        when(tenants.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(repository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));
        when(settings.current()).thenReturn(BillingFixtures.settings());
    }

    private Subscription stored(SubscriptionStatus status) {
        var s = subscription(tenantId, status);
        when(repository.findByTenantId(tenantId)).thenReturn(Optional.of(s));
        when(repository.findById(s.getId())).thenReturn(Optional.of(s));
        return s;
    }

    @Test
    void startTrialUsesTheTenantsTrialEndAndHappensOnce() {
        tenant.setSubscriptionExpiresAt(NOW.plusDays(14));
        when(repository.findByTenantId(tenantId)).thenReturn(Optional.empty());
        var s = lifecycle.startTrial(tenant);
        assertThat(s.getStatus()).isEqualTo(TRIAL);
        assertThat(s.getTrialEndsAt()).isEqualTo(NOW.plusDays(14));

        when(repository.findByTenantId(tenantId)).thenReturn(Optional.of(s));
        assertThat(lifecycle.startTrial(tenant)).isSameAs(s);
    }

    @Test
    void recordExistingMakesActiveTenantsPaidAndOthersTrials() {
        when(repository.existsByTenantId(tenantId)).thenReturn(false);
        tenant.setStatus(TenantStatus.ACTIVE);
        assertThat(lifecycle.recordExisting(tenantId)).isTrue();
        verify(repository).save(org.mockito.ArgumentMatchers.argThat(s -> s.getStatus() == ACTIVE
                && s.getCurrentPeriodEnd().equals(NOW.plusMonths(1))));

        when(repository.existsByTenantId(tenantId)).thenReturn(true);
        assertThat(lifecycle.recordExisting(tenantId)).isFalse();
    }

    @Test
    void requireRefusesATenantWithoutSubscription() {
        when(repository.findByTenantId(tenantId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> lifecycle.require(tenantId)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void paymentActivatesANewPeriodFromNowAndAppliesThePlan() {
        var s = stored(GRACE_PERIOD);
        s.setGraceEndsAt(NOW);
        var invoice = invoice(tenantId, InvoicePurpose.NEW_SUBSCRIPTION);
        invoice.setPlanCode("PROFESSIONAL");
        lifecycle.paid(invoice, "staff");
        assertThat(s.getStatus()).isEqualTo(ACTIVE);
        assertThat(s.getCurrentPeriodEnd()).isEqualTo(NOW.plusMonths(1));
        assertThat(s.getGraceEndsAt()).isNull();
        assertThat(invoice.getPeriodStart()).isEqualTo(NOW);
        assertThat(tenant.getMaxRecruiters()).isEqualTo(15);
        assertThat(tenant.getSubscriptionExpiresAt()).isEqualTo(NOW.plusMonths(1));
        verify(cache).evict(tenantId);
    }

    @Test
    void earlyRenewalContinuesFromThePeriodEnd() {
        var s = stored(ACTIVE);
        s.setCurrentPeriodEnd(NOW.plusDays(5));
        lifecycle.paid(invoice(tenantId, InvoicePurpose.RENEWAL), "staff");
        assertThat(s.getCurrentPeriodStart()).isEqualTo(NOW.plusDays(5));
        assertThat(s.getCurrentPeriodEnd()).isEqualTo(NOW.plusDays(5).plusMonths(1));
    }

    @Test
    void cancelKeepsAccessAndResumeGoesBack() {
        var s = stored(TRIAL);
        s.setTrialEndsAt(NOW.plusDays(3));
        lifecycle.cancel(tenantId, "o@x");
        assertThat(s.getStatus()).isEqualTo(CANCELLED);
        assertThat(lifecycle.cancel(tenantId, "o@x").getStatus()).isEqualTo(CANCELLED);
        lifecycle.resume(tenantId, "o@x");
        assertThat(s.getStatus()).isEqualTo(TRIAL);
        assertThatThrownBy(() -> lifecycle.resume(tenantId, "o@x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cancelIsRefusedWhenExpired() {
        stored(EXPIRED);
        assertThatThrownBy(() -> lifecycle.cancel(tenantId, "o@x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void extendGivesPaidMonthsAndChecksTheRange() {
        var s = stored(SUSPENDED);
        lifecycle.extend(tenantId, 2, "staff");
        assertThat(s.getStatus()).isEqualTo(ACTIVE);
        assertThat(s.getCurrentPeriodEnd()).isEqualTo(NOW.plusMonths(2));
        assertThatThrownBy(() -> lifecycle.extend(tenantId, 0, "staff")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void changePlanAndSetAccessEnd() {
        var s = stored(TRIAL);
        lifecycle.changePlan(tenantId, "PROFESSIONAL", "staff");
        assertThat(s.getPlanCode()).isEqualTo("PROFESSIONAL");
        assertThat(tenant.getPlan()).isEqualTo("PROFESSIONAL");
        lifecycle.setAccessEnd(tenantId, NOW.plusDays(30), "staff");
        assertThat(s.getTrialEndsAt()).isEqualTo(NOW.plusDays(30));
    }

    @Test
    void endedTrialStartsGrace() {
        var s = stored(TRIAL);
        s.setTrialEndsAt(NOW.minusHours(1));
        lifecycle.endTrial(s.getId());
        assertThat(s.getStatus()).isEqualTo(GRACE_PERIOD);
        assertThat(s.getGraceEndsAt()).isEqualTo(NOW.minusHours(1).plusDays(7));
        verify(notices).trialEnded(tenant, s);
    }

    @Test
    void endedPeriodIsPastDueOrExpiredWhenCancelled() {
        var s = stored(ACTIVE);
        s.setCurrentPeriodEnd(NOW.minusHours(1));
        lifecycle.endPeriod(s.getId());
        assertThat(s.getStatus()).isEqualTo(PAST_DUE);

        s.setStatus(CANCELLED);
        lifecycle.endPeriod(s.getId());
        assertThat(s.getStatus()).isEqualTo(EXPIRED);
    }

    @Test
    void graceEndsInSuspensionUnlessAPaymentIsBeingChecked() {
        var s = stored(PAST_DUE);
        s.setGraceEndsAt(NOW.minusHours(1));
        when(payments.existsByTenantIdAndStatus(tenantId, PaymentStatus.PENDING_VERIFICATION)).thenReturn(true);
        lifecycle.endGrace(s.getId());
        assertThat(s.getStatus()).isEqualTo(PAST_DUE);

        when(payments.existsByTenantIdAndStatus(tenantId, PaymentStatus.PENDING_VERIFICATION)).thenReturn(false);
        lifecycle.endGrace(s.getId());
        assertThat(s.getStatus()).isEqualTo(SUSPENDED);
        verify(notices).suspended(tenant, s);
    }

    @Test
    void expireOnlyTouchesSuspended() {
        var s = stored(ACTIVE);
        lifecycle.expire(s.getId());
        assertThat(s.getStatus()).isEqualTo(ACTIVE);
        s.setStatus(SUSPENDED);
        lifecycle.expire(s.getId());
        assertThat(s.getStatus()).isEqualTo(EXPIRED);
    }

    @Test
    void trialReminderGoesOnce() {
        var s = stored(TRIAL);
        lifecycle.remindTrialEnding(s.getId());
        lifecycle.remindTrialEnding(s.getId());
        verify(notices, org.mockito.Mockito.times(1)).trialEnding(tenant, s);
        assertThat(s.getTrialNoticeSentAt()).isEqualTo(NOW);
    }

    @Test
    void transitionsRefuseLeavingExpiredExceptByPaying() {
        assertThat(SubscriptionTransitions.allowed(EXPIRED, ACTIVE)).isTrue();
        assertThat(SubscriptionTransitions.allowed(EXPIRED, TRIAL)).isFalse();
        assertThatThrownBy(() -> SubscriptionTransitions.check(EXPIRED, SUSPENDED)).isInstanceOf(IllegalStateException.class);
        verify(notices, never()).ended(any(), any());
    }
}

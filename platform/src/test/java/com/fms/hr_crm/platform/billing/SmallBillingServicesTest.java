package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.platform.billing.dto.BillingSettingsDto;
import com.fms.hr_crm.platform.billing.dto.TaxRuleDto;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.plan.TestPlans;
import com.fms.hr_crm.platform.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.fms.hr_crm.platform.billing.BillingFixtures.CLOCK;
import static com.fms.hr_crm.platform.billing.BillingFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Settings, tax, numbering, gateway, access, notices, PDF and the daily run. */
class SmallBillingServicesTest {

    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

    @Test
    void settingsAreCreatedFromTheDefaultsThenEdited() {
        var repo = mock(BillingSettingsRepository.class);
        var taxRepo = mock(TaxRuleRepository.class);
        var props = new BillingProperties("pay@bank", "HR CRM", "Seller", null, null, 5, 20, 3, 2, "BILL");
        var service = new BillingSettingsService(repo, taxRepo, props, publisher);
        when(repo.findById(BillingSettings.ID)).thenReturn(Optional.empty());
        when(repo.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        var created = service.current();
        assertThat(created.getUpiId()).isEqualTo("pay@bank");
        assertThat(created.getGraceDays()).isEqualTo(5);
        assertThat(created.getInvoicePrefix()).isEqualTo("BILL");
        assertThat(service.view().upiId()).isNull();

        when(repo.findById(BillingSettings.ID)).thenReturn(Optional.of(created));
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var updated = service.update(new BillingSettingsDto("new@bank", " ", false, 10, 30, 7, 3, "inv", null, null, "GST1"),
                "boss");
        assertThat(updated.upiId()).isEqualTo("new@bank");
        assertThat(updated.payeeName()).isNull();
        assertThat(updated.invoicePrefix()).isEqualTo("INV");
    }

    @Test
    void taxRulesAreReplacedOnePerCountry() {
        var taxRepo = mock(TaxRuleRepository.class);
        var service = new BillingSettingsService(mock(BillingSettingsRepository.class), taxRepo,
                new BillingProperties(null, null, null, null, null, null, null, null, null, null), publisher);
        assertThatThrownBy(() -> service.replaceTaxRules(List.of(new TaxRuleDto("India", "GST", BigDecimal.TEN),
                new TaxRuleDto("india", "GST", BigDecimal.ONE)), "a")).isInstanceOf(IllegalArgumentException.class);
        when(taxRepo.findAllByOrderByCountryAsc()).thenReturn(List.of());
        service.replaceTaxRules(List.of(new TaxRuleDto(" UK ", "VAT", new BigDecimal("20"))), "a");
        verify(taxRepo).save(argThat(r -> r.getCountry().equals("UK") && r.getRate().scale() == 2));
        assertThat(service.taxRules()).isEmpty();
    }

    @Test
    void taxByCountryOrNone() {
        var repo = mock(TaxRuleRepository.class);
        var rule = new TaxRule();
        rule.setTaxName("GST");
        rule.setRate(new BigDecimal("18.00"));
        when(repo.findByCountryIgnoreCase("India")).thenReturn(Optional.of(rule));
        var calc = new TaxCalculator(repo);
        assertThat(calc.calculate("India", new BigDecimal("999")).amount()).isEqualByComparingTo("179.82");
        assertThat(calc.calculate("Nowhere", BigDecimal.TEN).name()).isNull();
        assertThat(calc.calculate(null, BigDecimal.TEN).amount()).isEqualByComparingTo("0");
    }

    @Test
    void invoiceNumbersCountPerYear() {
        var repo = mock(InvoiceCounterRepository.class);
        var counter = new InvoiceCounter(2027);
        when(repo.findWithLockByYear(2027)).thenReturn(Optional.of(counter));
        var numbers = new InvoiceNumbers(repo);
        assertThat(numbers.next("INV", 2027)).isEqualTo("INV-2027-00001");
        assertThat(numbers.next("INV", 2027)).isEqualTo("INV-2027-00002");
        when(repo.findWithLockByYear(2028)).thenReturn(Optional.empty());
        when(repo.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(numbers.next("INV", 2028)).isEqualTo("INV-2028-00001");
    }

    @Test
    void manualUpiBuildsTheLinkAndChecksTheUtr() {
        var gateway = new ManualUpiPaymentGateway();
        var invoice = BillingFixtures.invoice(UUID.randomUUID(), InvoicePurpose.NEW_SUBSCRIPTION);
        var i = gateway.instructions(invoice, BillingFixtures.settings());
        assertThat(i.paymentLink()).startsWith("upi://pay?pa=pay@bank&pn=HR%20CRM&am=1180.00&cu=INR&tn=INV-2027-00001");
        assertThat(i.showQr()).isTrue();
        var noUpi = new BillingSettings();
        assertThat(gateway.instructions(invoice, noUpi).paymentLink()).isNull();
        assertThat(gateway.normaliseReference(" 1234 5678 9012 ")).isEqualTo("123456789012");
        assertThatThrownBy(() -> gateway.normaliseReference("abc")).isInstanceOf(IllegalArgumentException.class);
        assertThat(gateway.needsManualVerification()).isTrue();
        assertThat(new PaymentGateways(List.of(gateway)).current()).isSameAs(gateway);
        assertThatThrownBy(() -> new PaymentGateways(List.of(gateway)).get("STRIPE")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void accessIsReadOnlyWhenSuspendedAndCarriesPlanFeatures() {
        var subs = mock(SubscriptionRepository.class);
        var tenants = mock(TenantRepository.class);
        var tenantId = UUID.randomUUID();
        var tenant = new Tenant();
        tenant.setId(tenantId);
        tenant.setPlan("PROFESSIONAL");
        tenant.setMaxRecruiters(15);
        when(tenants.findById(tenantId)).thenReturn(Optional.of(tenant));
        var professional = TestPlans.professional();
        professional.getFeatures().add(com.fms.hr_crm.platform.plan.PlanFeature.AI_CALLING);
        professional.setMaxTeams(10);
        var service = new SubscriptionAccessService(subs, tenants, TestPlans.catalogue(professional),
                new SubscriptionAccessCache());

        when(subs.findByTenantId(tenantId)).thenReturn(Optional.empty());
        var open = service.load(tenantId);
        assertThat(open.writable()).isTrue();
        assertThat(open.has("AI_CALLING")).isTrue();
        assertThat(open.limits().maxTeams()).isEqualTo(10);
        assertThat(open.limits().maxRecruiters()).isEqualTo(15);

        var s = BillingFixtures.subscription(tenantId, SubscriptionStatus.SUSPENDED);
        s.setPlanCode("PROFESSIONAL");
        when(subs.findByTenantId(tenantId)).thenReturn(Optional.of(s));
        var closed = service.access(tenantId);
        assertThat(closed.writable()).isFalse();
        assertThat(closed.message()).contains("read-only");
        assertThat(service.load(UUID.randomUUID()).writable()).isFalse();
    }

    @Test
    void noticesGoToTheOwnerWithTheInvoiceAttached() {
        var notices = new BillingNotices(publisher);
        var invoice = BillingFixtures.invoice(UUID.randomUUID(), InvoicePurpose.NEW_SUBSCRIPTION);
        notices.invoiceIssued(invoice, new byte[]{1});
        verify(publisher).publishEvent(argThat((Object e) -> e instanceof EmailRequestedEvent m
                && m.to().equals("owner@acme.local") && m.attachments().get(0).fileName().equals("INV-2027-00001.pdf")));
        var tenant = new Tenant();
        tenant.setName("Acme");
        var s = BillingFixtures.subscription(UUID.randomUUID(), SubscriptionStatus.GRACE_PERIOD);
        s.setGraceEndsAt(NOW);
        notices.trialEnded(tenant, s); // no address: nothing sent
        notices.paymentConfirmed(invoice, new byte[]{1});
        notices.paymentRejected(invoice, "1", "r");
        tenant.setAdminEmail("o@x");
        notices.trialEnding(tenant, s);
        notices.pastDue(tenant, s);
        notices.suspended(tenant, s);
        notices.ended(tenant, s);
        verify(publisher, org.mockito.Mockito.times(7)).publishEvent(any(EmailRequestedEvent.class));
    }

    @Test
    void pdfIsAPdf() {
        var invoice = BillingFixtures.invoice(UUID.randomUUID(), InvoicePurpose.NEW_SUBSCRIPTION);
        invoice.setDiscount(new BigDecimal("10.00"));
        invoice.setDiscountReason("launch");
        var bytes = new InvoicePdfRenderer().render(invoice);
        assertThat(new String(bytes, 0, 4)).isEqualTo("%PDF");
    }

    @Test
    void dailyRunVisitsEachKindAndSurvivesAFailure() {
        var repo = mock(SubscriptionRepository.class);
        var lifecycle = mock(SubscriptionLifecycle.class);
        var invoices = mock(InvoiceService.class);
        var usage = mock(com.fms.hr_crm.platform.billing.usage.UsageMeteringService.class);
        when(usage.recordAll()).thenReturn(2);
        var settings = mock(BillingSettingsService.class);
        when(settings.current()).thenReturn(BillingFixtures.settings());
        var trial = BillingFixtures.subscription(UUID.randomUUID(), SubscriptionStatus.TRIAL);
        when(repo.findByStatusAndTrialEndsAtBefore(any(), any())).thenReturn(List.of(trial));
        when(repo.findByStatusAndTrialNoticeSentAtIsNullAndTrialEndsAtBefore(any(), any())).thenReturn(List.of(trial));
        org.mockito.Mockito.doThrow(new IllegalStateException("boom")).when(lifecycle).endTrial(trial.getId());
        var result = new BillingDailyRun(repo, lifecycle, invoices, settings, CLOCK, usage).run();
        assertThat(result.trialsEnded()).isEqualTo(1);
        assertThat(result.trialReminders()).isEqualTo(1);
        assertThat(result.failures()).isEqualTo(1);
        assertThat(result.usageFailures()).isEqualTo(2);
        verify(lifecycle).remindTrialEnding(trial.getId());
        verify(invoices, never()).issueRenewal(any());
        new BillingJobs(new BillingDailyRun(repo, lifecycle, invoices, settings, CLOCK, usage)).daily();
    }

    @Test
    void viewsCarryTheCustomerMessage() {
        var s = BillingFixtures.subscription(UUID.randomUUID(), SubscriptionStatus.CANCELLED);
        s.setTrialEndsAt(NOW);
        assertThat(SubscriptionViews.of(s, "Starter").message()).contains("cancelled");
        s.setStatus(SubscriptionStatus.EXPIRED);
        assertThat(SubscriptionViews.message(s)).contains("ended");
        s.setStatus(SubscriptionStatus.ACTIVE);
        assertThat(SubscriptionViews.message(s)).isNull();
        assertThat(SubscriptionViews.date(null)).isEqualTo("-");
    }
}

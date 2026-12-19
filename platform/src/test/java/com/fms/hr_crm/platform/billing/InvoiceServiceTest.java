package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.plan.TestPlans;
import com.fms.hr_crm.platform.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.fms.hr_crm.platform.billing.BillingFixtures.CLOCK;
import static com.fms.hr_crm.platform.billing.BillingFixtures.NOW;
import static com.fms.hr_crm.platform.billing.BillingFixtures.subscription;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InvoiceServiceTest {

    private final InvoiceRepository repository = mock(InvoiceRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final TaxRuleRepository taxRules = mock(TaxRuleRepository.class);
    private final InvoiceNumbers numbers = mock(InvoiceNumbers.class);
    private final BillingSettingsService settings = mock(BillingSettingsService.class);
    private final InvoicePdfRenderer pdf = mock(InvoicePdfRenderer.class);
    private final BillingNotices notices = mock(BillingNotices.class);
    private final InvoiceService service = new InvoiceService(repository, payments, subscriptions, tenants,
            TestPlans.catalogue(TestPlans.starter(), TestPlans.professional(), TestPlans.enterprise()),
            new TaxCalculator(taxRules), numbers, settings, pdf, notices, mock(ApplicationEventPublisher.class), CLOCK);

    private final UUID tenantId = UUID.randomUUID();
    private Subscription subscription;

    @BeforeEach
    void setUp() {
        subscription = subscription(tenantId, SubscriptionStatus.TRIAL);
        when(subscriptions.findByTenantId(tenantId)).thenReturn(Optional.of(subscription));
        var tenant = new Tenant();
        tenant.setId(tenantId);
        tenant.setName("Acme");
        tenant.setAdminEmail("o@acme");
        tenant.setCountry("India");
        when(tenants.findById(tenantId)).thenReturn(Optional.of(tenant));
        var rule = new TaxRule();
        rule.setCountry("India");
        rule.setTaxName("GST");
        rule.setRate(new BigDecimal("18.00"));
        when(taxRules.findByCountryIgnoreCase("India")).thenReturn(Optional.of(rule));
        when(numbers.next(anyString(), anyInt())).thenReturn("INV-2027-00001");
        when(settings.current()).thenReturn(BillingFixtures.settings());
        when(repository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(repository.findFirstByTenantIdAndStatusOrderByIssuedAtDesc(tenantId, InvoiceStatus.AWAITING_PAYMENT))
                .thenReturn(Optional.empty());
    }

    @Test
    void invoiceForAPlanAddsGstAndIsEmailed() {
        var invoice = service.forPlan(tenantId, "PROFESSIONAL", BillingCycle.MONTHLY, false, "o@acme");
        assertThat(invoice.getSubtotal()).isEqualByComparingTo("25");
        assertThat(invoice.getTaxAmount()).isEqualByComparingTo("4.50");
        assertThat(invoice.getTotal()).isEqualByComparingTo("29.50");
        assertThat(invoice.getPurpose()).isEqualTo(InvoicePurpose.NEW_SUBSCRIPTION);
        assertThat(invoice.getDueAt()).isEqualTo(NOW.plusDays(7));
        verify(notices).invoiceIssued(any(), any());
    }

    @Test
    void annualWithoutAnnualPriceIsTwelveMonths() {
        var invoice = service.forPlan(tenantId, "STARTER", BillingCycle.ANNUAL, false, "o@acme");
        assertThat(invoice.getSubtotal()).isEqualByComparingTo("120");
    }

    @Test
    void customersCannotBuyPlansNotSoldOnline() {
        assertThatThrownBy(() -> service.forPlan(tenantId, "ENTERPRISE", BillingCycle.MONTHLY, false, "o"))
                .isInstanceOf(IllegalArgumentException.class);
        // staff can, but an unpriced plan still can't be invoiced
        assertThatThrownBy(() -> service.forPlan(tenantId, "ENTERPRISE", BillingCycle.MONTHLY, true, "s"))
                .hasMessageContaining("agreement");
    }

    @Test
    void anOpenInvoiceForTheSamePlanIsReusedAndAnotherIsReplaced() {
        var open = BillingFixtures.invoice(tenantId, InvoicePurpose.NEW_SUBSCRIPTION);
        when(repository.findFirstByTenantIdAndStatusOrderByIssuedAtDesc(tenantId, InvoiceStatus.AWAITING_PAYMENT))
                .thenReturn(Optional.of(open));
        assertThat(service.forPlan(tenantId, "STARTER", BillingCycle.MONTHLY, false, "o")).isSameAs(open);

        service.forPlan(tenantId, "PROFESSIONAL", BillingCycle.MONTHLY, false, "o");
        assertThat(open.getStatus()).isEqualTo(InvoiceStatus.VOID);
    }

    @Test
    void noPlanChangeWhileAPaymentIsChecked() {
        var open = BillingFixtures.invoice(tenantId, InvoicePurpose.NEW_SUBSCRIPTION);
        when(repository.findFirstByTenantIdAndStatusOrderByIssuedAtDesc(tenantId, InvoiceStatus.AWAITING_PAYMENT))
                .thenReturn(Optional.of(open));
        when(payments.existsByInvoiceIdAndStatus(open.getId(), PaymentStatus.PENDING_VERIFICATION)).thenReturn(true);
        assertThatThrownBy(() -> service.forPlan(tenantId, "PROFESSIONAL", BillingCycle.MONTHLY, false, "o"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void renewalOfAPaidSubscriptionContinuesItsPeriod() {
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setCurrentPeriodEnd(NOW.plusDays(5));
        when(subscriptions.findById(subscription.getId())).thenReturn(Optional.of(subscription));
        service.issueRenewal(subscription.getId());
        verify(repository).save(org.mockito.ArgumentMatchers.argThat(i -> i.getPurpose() == InvoicePurpose.RENEWAL
                && i.getPeriodStart().equals(NOW.plusDays(5)) && i.getDueAt().equals(NOW.plusDays(5))));
    }

    @Test
    void renewalIsSkippedWhenNotActive() {
        when(subscriptions.findById(subscription.getId())).thenReturn(Optional.of(subscription));
        service.issueRenewal(subscription.getId());
        verify(repository, never()).save(any());
    }

    @Test
    void discountRecalculatesTaxAndVoidRefusesPaid() {
        var invoice = BillingFixtures.invoice(tenantId, InvoicePurpose.NEW_SUBSCRIPTION);
        invoice.setCustomerCountry("India");
        when(repository.findById(invoice.getId())).thenReturn(Optional.of(invoice));
        service.applyDiscount(invoice.getId(), new BigDecimal("100"), "launch", "s");
        assertThat(invoice.getTotal()).isEqualByComparingTo("1062.00");
        assertThatThrownBy(() -> service.applyDiscount(invoice.getId(), new BigDecimal("5000"), "x", "s"))
                .isInstanceOf(IllegalArgumentException.class);

        service.voidInvoice(invoice.getId(), "mistake", "s");
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.VOID);
        assertThatThrownBy(() -> service.voidInvoice(invoice.getId(), "again", "s")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void readsAreScopedToTheTenant() {
        var invoice = BillingFixtures.invoice(tenantId, InvoicePurpose.NEW_SUBSCRIPTION);
        when(repository.findByTenantIdOrderByIssuedAtDesc(tenantId)).thenReturn(List.of(invoice));
        when(repository.findByIdAndTenantId(invoice.getId(), tenantId)).thenReturn(Optional.of(invoice));
        assertThat(service.forTenant(tenantId)).containsExactly(invoice);
        assertThat(service.forTenant(tenantId, invoice.getId())).isSameAs(invoice);
        assertThatThrownBy(() -> service.forTenant(UUID.randomUUID(), invoice.getId())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.require(UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.open(tenantId)).isEmpty();
        when(repository.findAllByOrderByIssuedAtDesc(any())).thenReturn(Page.empty());
        when(repository.findByStatusOrderByIssuedAtDesc(any(), any())).thenReturn(Page.empty());
        assertThat(service.list(null, 0, 10)).isEmpty();
        assertThat(service.list(InvoiceStatus.PAID, 0, 10)).isEmpty();
        when(pdf.render(invoice)).thenReturn(new byte[]{1});
        assertThat(service.pdf(invoice)).hasSize(1);
    }
}

package com.fms.hr_crm.platform.api;

import com.fms.hr_crm.common.api.platform.TenantBillingApi;
import com.fms.hr_crm.platform.billing.BillingCycle;
import com.fms.hr_crm.platform.billing.BillingSettingsService;
import com.fms.hr_crm.platform.billing.Invoice;
import com.fms.hr_crm.platform.billing.InvoiceService;
import com.fms.hr_crm.platform.billing.PaymentGateways;
import com.fms.hr_crm.platform.billing.PaymentService;
import com.fms.hr_crm.platform.billing.Subscription;
import com.fms.hr_crm.platform.billing.SubscriptionLifecycle;
import com.fms.hr_crm.platform.billing.SubscriptionViews;
import com.fms.hr_crm.platform.plan.Plan;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** A tenant's own billing, for the tenant module's Billing screen. Every call is scoped to the given tenant. */
@Component
@RequiredArgsConstructor
public class TenantBillingApiAdapter implements TenantBillingApi {

    private final SubscriptionLifecycle lifecycle;
    private final InvoiceService invoiceService;
    private final PaymentService paymentService;
    private final PaymentGateways gateways;
    private final BillingSettingsService settingsService;
    private final PlanCatalogue planCatalogue;

    @Override
    @Transactional
    public BillingOverview overview(UUID tenantId) {
        var subscription = view(lifecycle.require(tenantId));
        var open = invoiceService.open(tenantId);
        var instructions = open.map(i -> gateways.current().instructions(i, settingsService.current())).orElse(null);
        var pending = open.flatMap(i -> paymentService.pendingFor(i.getId()).map(p -> SubscriptionViews.of(p, i.getNumber())))
                .orElse(null);
        return new BillingOverview(subscription, open.map(SubscriptionViews::of).orElse(null), instructions, pending);
    }

    @Override
    public List<InvoiceView> invoices(UUID tenantId) {
        return invoiceService.forTenant(tenantId).stream().map(SubscriptionViews::of).toList();
    }

    @Override
    public InvoicePdf invoicePdf(UUID tenantId, UUID invoiceId) {
        Invoice invoice = invoiceService.forTenant(tenantId, invoiceId);
        return new InvoicePdf(invoice.getNumber() + ".pdf", invoiceService.pdf(invoice));
    }

    @Override
    public InvoiceView choosePlan(UUID tenantId, String planCode, String billingCycle, String actor) {
        return SubscriptionViews.of(invoiceService.forPlan(tenantId, planCode, cycle(billingCycle), false, actor));
    }

    @Override
    public PaymentView submitPayment(UUID tenantId, UUID invoiceId, String reference, LocalDate paidOn, String actor) {
        var payment = paymentService.submit(tenantId, invoiceId, reference, paidOn, actor);
        return SubscriptionViews.of(payment, invoiceService.forTenant(tenantId, invoiceId).getNumber());
    }

    @Override
    public SubscriptionView cancel(UUID tenantId, String actor) {
        return view(lifecycle.cancel(tenantId, actor));
    }

    @Override
    public SubscriptionView resume(UUID tenantId, String actor) {
        return view(lifecycle.resume(tenantId, actor));
    }

    private SubscriptionView view(Subscription s) {
        return SubscriptionViews.of(s, planCatalogue.find(s.getPlanCode()).map(Plan::getName).orElse(s.getPlanCode()));
    }

    private static BillingCycle cycle(String value) {
        try {
            return BillingCycle.valueOf(value == null ? "MONTHLY" : value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Billing cycle must be MONTHLY or ANNUAL");
        }
    }
}

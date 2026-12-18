package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.plan.Plan;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.fms.hr_crm.platform.billing.SubscriptionStatus.ACTIVE;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.CANCELLED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.PAST_DUE;

/**
 * Issues invoices for a plan and keeps at most one unpaid invoice per tenant: choosing another plan replaces the
 * unpaid one, unless a payment for it is waiting for verification.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceService {

    private static final int DAYS_TO_PAY = 7;

    private final InvoiceRepository repository;
    private final PaymentRepository paymentRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final TenantRepository tenantRepository;
    private final PlanCatalogue planCatalogue;
    private final TaxCalculator taxCalculator;
    private final InvoiceNumbers numbers;
    private final BillingSettingsService settingsService;
    private final InvoicePdfRenderer pdfRenderer;
    private final BillingNotices notices;
    private final ApplicationEventPublisher publisher;
    private final BillingClock clock;

    /**
     * The invoice for moving to (or renewing) this plan. Customers may only pick plans sold online, or renew the plan
     * they are on; staff and the renewal job may invoice any priced plan.
     */
    @Transactional
    public Invoice forPlan(UUID tenantId, String planCode, BillingCycle cycle, boolean byStaff, String actor) {
        var plan = planCatalogue.require(planCode);
        var subscription = subscriptionRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("No subscription for tenant " + tenantId));
        var samePlan = plan.getCode().equals(subscription.getPlanCode());
        if (!byStaff && !(plan.isActive() && plan.isSelfService()) && !samePlan) {
            throw new IllegalArgumentException("The " + plan.getName() + " plan can't be bought online. Please contact us.");
        }
        var price = price(plan, cycle);

        var open = repository.findFirstByTenantIdAndStatusOrderByIssuedAtDesc(tenantId, InvoiceStatus.AWAITING_PAYMENT);
        if (open.isPresent()) {
            var existing = open.get();
            if (existing.getPlanCode().equals(plan.getCode()) && existing.getBillingCycle() == cycle) {
                return existing;
            }
            if (paymentRepository.existsByInvoiceIdAndStatus(existing.getId(), PaymentStatus.PENDING_VERIFICATION)) {
                throw new IllegalStateException("Your payment for " + existing.getNumber()
                        + " is being checked. You can change plan once it is confirmed or rejected.");
            }
            voidInvoice(existing, "Replaced by a new invoice", actor);
        }

        var purpose = purpose(subscription, plan, cycle);
        var tenant = tenantRepository.findById(tenantId).orElseThrow();
        var settings = settingsService.current();
        var now = clock.now();
        var invoice = new Invoice();
        invoice.setTenantId(tenantId);
        invoice.setNumber(numbers.next(settings.getInvoicePrefix(), now.getYear()));
        invoice.setPurpose(purpose);
        invoice.setPlanCode(plan.getCode());
        invoice.setPlanName(plan.getName());
        invoice.setBillingCycle(cycle);
        invoice.setCustomerName(tenant.getName());
        invoice.setCustomerEmail(tenant.getAdminEmail());
        invoice.setCustomerCountry(tenant.getCountry());
        invoice.setSellerName(settings.getSellerName());
        invoice.setSellerAddress(settings.getSellerAddress());
        invoice.setSellerTaxId(settings.getSellerTaxId());
        invoice.setCurrency(plan.getCurrency());
        invoice.setSubtotal(price);
        invoice.setIssuedAt(now);
        invoice.setDueAt(purpose == InvoicePurpose.RENEWAL && subscription.getCurrentPeriodEnd() != null
                ? subscription.getCurrentPeriodEnd() : now.plusDays(DAYS_TO_PAY));
        invoice.setCreatedBy(actor);
        if (purpose == InvoicePurpose.RENEWAL) {
            invoice.setPeriodStart(subscription.getCurrentPeriodEnd());
            invoice.setPeriodEnd(subscription.getCurrentPeriodEnd().plusMonths(cycle.months()));
        }
        totals(invoice);
        var saved = repository.save(invoice);
        log.info("Invoice {} issued to tenant {}: {} {} {}", saved.getNumber(), tenantId, plan.getCode(), cycle,
                saved.getTotal());
        audit(saved, actor, AuditAction.INVOICE_ISSUED, "Invoice " + saved.getNumber() + " issued: " + plan.getCode()
                + " " + cycle + ", " + saved.getCurrency() + " " + saved.getTotal());
        notices.invoiceIssued(saved, pdfRenderer.render(saved));
        return saved;
    }

    /** The renewal invoice of a paid subscription nearing its end (daily job); nothing if one is open already. */
    @Transactional
    public void issueRenewal(UUID subscriptionId) {
        var s = subscriptionRepository.findById(subscriptionId).orElseThrow();
        if (s.getStatus() != ACTIVE || s.getCurrentPeriodEnd() == null
                || repository.findFirstByTenantIdAndStatusOrderByIssuedAtDesc(s.getTenantId(),
                InvoiceStatus.AWAITING_PAYMENT).isPresent()) {
            return;
        }
        var plan = planCatalogue.find(s.getPlanCode());
        if (plan.isEmpty() || plan.get().getMonthlyPrice() == null) {
            log.warn("Tenant {} is on plan {} which has no price; no renewal invoice", s.getTenantId(), s.getPlanCode());
            return;
        }
        forPlan(s.getTenantId(), s.getPlanCode(), s.getBillingCycle(), true, "system");
    }

    /** Platform staff give a discount on an unpaid invoice; tax and total follow. */
    @Transactional
    public Invoice applyDiscount(UUID invoiceId, BigDecimal amount, String reason, String actor) {
        var invoice = require(invoiceId);
        requireUnpaid(invoice);
        if (amount.signum() < 0 || amount.compareTo(invoice.getSubtotal()) > 0) {
            throw new IllegalArgumentException("The discount must be between 0 and " + invoice.getSubtotal());
        }
        invoice.setDiscount(amount.setScale(2, RoundingMode.HALF_UP));
        invoice.setDiscountReason(reason);
        totals(invoice);
        audit(invoice, actor, AuditAction.INVOICE_UPDATED, "Discount " + amount + " on " + invoice.getNumber()
                + " (" + reason + ")");
        return repository.save(invoice);
    }

    /** Platform staff withdraw an unpaid invoice. */
    @Transactional
    public Invoice voidInvoice(UUID invoiceId, String reason, String actor) {
        var invoice = require(invoiceId);
        requireUnpaid(invoice);
        if (paymentRepository.existsByInvoiceIdAndStatus(invoiceId, PaymentStatus.PENDING_VERIFICATION)) {
            throw new IllegalStateException("A payment for this invoice is waiting for verification");
        }
        return voidInvoice(invoice, reason, actor);
    }

    private Invoice voidInvoice(Invoice invoice, String reason, String actor) {
        invoice.setStatus(InvoiceStatus.VOID);
        invoice.setVoidedAt(clock.now());
        invoice.setVoidReason(reason);
        log.info("Invoice {} void: {}", invoice.getNumber(), reason);
        audit(invoice, actor, AuditAction.INVOICE_UPDATED, "Invoice " + invoice.getNumber() + " void: " + reason);
        return repository.save(invoice);
    }

    @Transactional(readOnly = true)
    public Optional<Invoice> open(UUID tenantId) {
        return repository.findFirstByTenantIdAndStatusOrderByIssuedAtDesc(tenantId, InvoiceStatus.AWAITING_PAYMENT);
    }

    @Transactional(readOnly = true)
    public List<Invoice> forTenant(UUID tenantId) {
        return repository.findByTenantIdOrderByIssuedAtDesc(tenantId);
    }

    /** The tenant's invoice; a 400 for someone else's. */
    @Transactional(readOnly = true)
    public Invoice forTenant(UUID tenantId, UUID invoiceId) {
        return repository.findByIdAndTenantId(invoiceId, tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found"));
    }

    @Transactional(readOnly = true)
    public Invoice require(UUID invoiceId) {
        return repository.findById(invoiceId).orElseThrow(() -> new IllegalArgumentException("Invoice not found"));
    }

    @Transactional(readOnly = true)
    public Page<Invoice> list(InvoiceStatus status, int page, int size) {
        var pageable = PageRequest.of(page, Math.min(size, 100));
        return status == null ? repository.findAllByOrderByIssuedAtDesc(pageable)
                : repository.findByStatusOrderByIssuedAtDesc(status, pageable);
    }

    public byte[] pdf(Invoice invoice) {
        return pdfRenderer.render(invoice);
    }

    private static void requireUnpaid(Invoice invoice) {
        if (invoice.getStatus() != InvoiceStatus.AWAITING_PAYMENT) {
            throw new IllegalStateException("Invoice " + invoice.getNumber() + " is " + invoice.getStatus());
        }
    }

    private static BigDecimal price(Plan plan, BillingCycle cycle) {
        if (plan.getMonthlyPrice() == null) {
            throw new IllegalArgumentException("The " + plan.getName() + " plan is priced by agreement. Please contact us.");
        }
        var price = cycle == BillingCycle.ANNUAL
                ? (plan.getAnnualPrice() != null ? plan.getAnnualPrice() : plan.getMonthlyPrice().multiply(BigDecimal.valueOf(12)))
                : plan.getMonthlyPrice();
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    private static InvoicePurpose purpose(Subscription s, Plan plan, BillingCycle cycle) {
        var paying = s.everPaid() && (s.getStatus() == ACTIVE || s.getStatus() == PAST_DUE || s.getStatus() == CANCELLED);
        if (!paying) {
            return InvoicePurpose.NEW_SUBSCRIPTION;
        }
        return plan.getCode().equals(s.getPlanCode()) && cycle == s.getBillingCycle()
                ? InvoicePurpose.RENEWAL : InvoicePurpose.PLAN_CHANGE;
    }

    private void totals(Invoice invoice) {
        var taxable = invoice.getSubtotal().subtract(invoice.getDiscount());
        var tax = taxCalculator.calculate(invoice.getCustomerCountry(), taxable);
        invoice.setTaxName(tax.name());
        invoice.setTaxRate(tax.rate());
        invoice.setTaxAmount(tax.amount());
        invoice.setTotal(taxable.add(tax.amount()).setScale(2, RoundingMode.HALF_UP));
    }

    private void audit(Invoice invoice, String actor, AuditAction action, String details) {
        publisher.publishEvent(new PlatformAuditEvent(this, invoice.getTenantId(), actor, action, details));
    }
}

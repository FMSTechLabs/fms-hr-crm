package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.TenantStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Payments towards invoices: the customer reports one, platform staff confirm or reject it (manual methods), and a
 * confirmed payment pays the invoice and activates the subscription. Confirming twice does nothing the second time.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private static final int OLDEST_PAYMENT_DAYS = 60;

    private final PaymentRepository repository;
    private final InvoiceRepository invoiceRepository;
    private final TenantRepository tenantRepository;
    private final PaymentGateways gateways;
    private final SubscriptionLifecycle lifecycle;
    private final TenantStatusService tenantStatusService;
    private final InvoicePdfRenderer pdfRenderer;
    private final BillingNotices notices;
    private final ApplicationEventPublisher publisher;
    private final BillingClock clock;
    private final io.micrometer.core.instrument.MeterRegistry meters;

    /** The customer reports paying this invoice. A transaction id can be reported once, ever. */
    @Transactional
    public Payment submit(UUID tenantId, UUID invoiceId, String reference, LocalDate paidOn, String actor) {
        var invoice = invoiceRepository.findByIdAndTenantId(invoiceId, tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found"));
        if (invoice.getStatus() != InvoiceStatus.AWAITING_PAYMENT) {
            throw new IllegalStateException("Invoice " + invoice.getNumber() + " is not waiting for payment");
        }
        if (repository.existsByInvoiceIdAndStatus(invoiceId, PaymentStatus.PENDING_VERIFICATION)) {
            throw new IllegalStateException("A payment for " + invoice.getNumber() + " is already being checked");
        }
        var gateway = gateways.current();
        var normalised = gateway.normaliseReference(reference);
        var today = clock.today();
        if (paidOn == null || paidOn.isAfter(today.plusDays(1)) || paidOn.isBefore(today.minusDays(OLDEST_PAYMENT_DAYS))) {
            throw new IllegalArgumentException("The payment date must be within the last " + OLDEST_PAYMENT_DAYS + " days");
        }
        if (repository.existsByReference(normalised)) {
            throw new IllegalStateException("This transaction id has already been submitted");
        }
        var payment = new Payment();
        payment.setInvoiceId(invoiceId);
        payment.setTenantId(tenantId);
        payment.setGateway(gateway.id());
        payment.setReference(normalised);
        payment.setAmount(invoice.getTotal());
        payment.setCurrency(invoice.getCurrency());
        payment.setPaidOn(paidOn);
        payment.setSubmittedBy(actor);
        payment.setSubmittedAt(clock.now());
        try {
            payment = repository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException e) {
            throw new IllegalStateException("This transaction id has already been submitted");
        }
        log.info("Payment for {} reported by {} (tenant {}), waiting for verification", invoice.getNumber(), actor, tenantId);
        meters.counter(com.fms.hr_crm.common.observability.MetricNames.PAYMENTS, "event", "reported").increment();
        audit(tenantId, actor, AuditAction.PAYMENT_SUBMITTED, "Payment " + masked(normalised) + " for "
                + invoice.getNumber() + " reported");
        return payment;
    }

    /** Staff found the money: the invoice is paid and the subscription active. */
    @Transactional
    public Payment confirm(UUID paymentId, String actor) {
        var payment = require(paymentId);
        if (payment.getStatus() == PaymentStatus.CONFIRMED) {
            return payment;
        }
        requirePending(payment);
        var invoice = invoiceRepository.findById(payment.getInvoiceId()).orElseThrow();
        var now = clock.now();
        payment.setStatus(PaymentStatus.CONFIRMED);
        payment.setVerifiedBy(actor);
        payment.setVerifiedAt(now);
        invoice.setStatus(InvoiceStatus.PAID);
        invoice.setPaidAt(now);
        lifecycle.paid(invoice, actor);
        invoiceRepository.save(invoice);
        repository.save(payment);
        var tenant = tenantRepository.findById(invoice.getTenantId()).orElseThrow();
        if (tenant.getStatus() == TenantStatus.TRIAL) {
            tenantStatusService.activate(tenant.getId(), actor);
        }
        log.info("Payment for {} confirmed by {}", invoice.getNumber(), actor);
        meters.counter(com.fms.hr_crm.common.observability.MetricNames.PAYMENTS, "event", "confirmed").increment();
        audit(invoice.getTenantId(), actor, AuditAction.PAYMENT_CONFIRMED, "Payment " + masked(payment.getReference())
                + " for " + invoice.getNumber() + " confirmed");
        notices.paymentConfirmed(invoice, pdfRenderer.render(invoice));
        return payment;
    }

    /** Staff could not find the money; the customer is told why and may report again. */
    @Transactional
    public Payment reject(UUID paymentId, String reason, String actor) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Give the customer a reason");
        }
        var payment = require(paymentId);
        requirePending(payment);
        payment.setStatus(PaymentStatus.REJECTED);
        payment.setRejectionReason(reason.trim());
        payment.setVerifiedBy(actor);
        payment.setVerifiedAt(clock.now());
        var invoice = invoiceRepository.findById(payment.getInvoiceId()).orElseThrow();
        log.info("Payment for {} rejected by {}", invoice.getNumber(), actor);
        meters.counter(com.fms.hr_crm.common.observability.MetricNames.PAYMENTS, "event", "rejected").increment();
        audit(payment.getTenantId(), actor, AuditAction.PAYMENT_REJECTED, "Payment " + masked(payment.getReference())
                + " for " + invoice.getNumber() + " rejected: " + reason);
        notices.paymentRejected(invoice, payment.getReference(), reason.trim());
        return repository.save(payment);
    }

    /**
     * Staff returned a confirmed payment (outside the system, e.g. a UPI refund). The invoice is marked refunded; the
     * subscription is left for staff to change.
     */
    @Transactional
    public Payment refund(UUID paymentId, String reason, String actor) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Give a reason for the refund");
        }
        var payment = require(paymentId);
        if (payment.getStatus() != PaymentStatus.CONFIRMED) {
            throw new IllegalStateException("Only a confirmed payment can be refunded");
        }
        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setRefundedAt(clock.now());
        payment.setRefundReason(reason.trim());
        var invoice = invoiceRepository.findById(payment.getInvoiceId()).orElseThrow();
        invoice.setStatus(InvoiceStatus.REFUNDED);
        invoiceRepository.save(invoice);
        log.info("Payment for {} refunded by {}", invoice.getNumber(), actor);
        meters.counter(com.fms.hr_crm.common.observability.MetricNames.PAYMENTS, "event", "refunded").increment();
        audit(payment.getTenantId(), actor, AuditAction.PAYMENT_REFUNDED, "Payment for " + invoice.getNumber()
                + " refunded: " + reason);
        return repository.save(payment);
    }

    @Transactional(readOnly = true)
    public List<Payment> pending() {
        return repository.findByStatusOrderBySubmittedAtAsc(PaymentStatus.PENDING_VERIFICATION);
    }

    @Transactional(readOnly = true)
    public List<Payment> byStatus(PaymentStatus status) {
        return repository.findByStatusOrderBySubmittedAtAsc(status);
    }

    @Transactional(readOnly = true)
    public List<Payment> forTenant(UUID tenantId) {
        return repository.findByTenantIdOrderBySubmittedAtDesc(tenantId);
    }

    @Transactional(readOnly = true)
    public Optional<Payment> pendingFor(UUID invoiceId) {
        return repository.findByInvoiceIdOrderBySubmittedAtDesc(invoiceId).stream()
                .filter(p -> p.getStatus() == PaymentStatus.PENDING_VERIFICATION).findFirst();
    }

    private Payment require(UUID paymentId) {
        return repository.findById(paymentId).orElseThrow(() -> new IllegalArgumentException("Payment not found"));
    }

    private static void requirePending(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            throw new IllegalStateException("This payment is already " + payment.getStatus());
        }
    }

    /** The last four digits only, for audit text. */
    static String masked(String reference) {
        return reference.length() <= 4 ? reference : "…" + reference.substring(reference.length() - 4);
    }

    private void audit(UUID tenantId, String actor, AuditAction action, String details) {
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor, action, details));
    }
}

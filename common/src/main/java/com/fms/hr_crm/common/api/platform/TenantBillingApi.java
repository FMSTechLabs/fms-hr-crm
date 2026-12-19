package com.fms.hr_crm.common.api.platform;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** A tenant's own billing: subscription, invoices and paying them (implemented in platform). */
public interface TenantBillingApi {

    BillingOverview overview(UUID tenantId);

    List<InvoiceView> invoices(UUID tenantId);

    /** The invoice as a PDF; a 400 if it is not the tenant's. */
    InvoicePdf invoicePdf(UUID tenantId, UUID invoiceId);

    /** Issues (or returns the open) invoice for moving to or renewing a plan. */
    InvoiceView choosePlan(UUID tenantId, String planCode, String billingCycle, String actor);

    /** The customer reports a payment (e.g. a UPI transaction id) for staff to verify. */
    PaymentView submitPayment(UUID tenantId, UUID invoiceId, String reference, LocalDate paidOn, String actor);

    /** Cancels at the end of the trial or paid period. */
    SubscriptionView cancel(UUID tenantId, String actor);

    /** Takes back a cancellation before it takes effect. */
    SubscriptionView resume(UUID tenantId, String actor);

    record SubscriptionView(String status, String planCode, String planName, String billingCycle,
                            LocalDateTime trialEndsAt, LocalDateTime currentPeriodEnd, LocalDateTime graceEndsAt,
                            LocalDateTime accessEndsAt, boolean writable, String message) {}

    record InvoiceView(UUID id, String number, String status, String purpose, String planCode, String planName,
                       String billingCycle, LocalDateTime periodStart, LocalDateTime periodEnd, String currency,
                       BigDecimal subtotal, BigDecimal discount, String discountReason, String taxName,
                       BigDecimal taxRate, BigDecimal taxAmount, BigDecimal total, LocalDateTime issuedAt,
                       LocalDateTime dueAt, LocalDateTime paidAt, String customerName) {}

    /** How to pay an invoice. {@code paymentLink} is a upi:// link for manual UPI (also what a QR code holds). */
    record PaymentInstructions(String gateway, String payee, String payeeName, String paymentLink, boolean showQr,
                               BigDecimal amount, String currency, String note) {}

    record PaymentView(UUID id, UUID invoiceId, String invoiceNumber, String gateway, String status, String reference,
                       BigDecimal amount, String currency, LocalDate paidOn, LocalDateTime submittedAt,
                       String submittedBy, String rejectionReason, LocalDateTime verifiedAt) {}

    record BillingOverview(SubscriptionView subscription, InvoiceView openInvoice, PaymentInstructions instructions,
                           PaymentView pendingPayment) {}

    record InvoicePdf(String fileName, byte[] content) {}
}

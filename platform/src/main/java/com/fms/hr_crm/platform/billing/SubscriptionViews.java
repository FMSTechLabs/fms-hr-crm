package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.common.api.platform.TenantBillingApi.InvoiceView;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.PaymentView;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.SubscriptionView;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Subscriptions, invoices and payments as customers and staff see them, with the customer-facing messages. */
public final class SubscriptionViews {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private SubscriptionViews() {}

    public static SubscriptionView of(Subscription s, String planName) {
        return new SubscriptionView(s.getStatus().name(), s.getPlanCode(), planName, s.getBillingCycle().name(),
                s.getTrialEndsAt(), s.getCurrentPeriodEnd(), s.getGraceEndsAt(), s.accessEndsAt(),
                s.getStatus().writable(), message(s));
    }

    /** What the customer is told about their subscription; null when there is nothing to say. */
    public static String message(Subscription s) {
        return switch (s.getStatus()) {
            case TRIAL, ACTIVE -> null;
            case GRACE_PERIOD -> "Your free trial has ended. Pay for a plan by " + date(s.getGraceEndsAt())
                    + " to keep full access.";
            case PAST_DUE -> "Your renewal is unpaid. Pay by " + date(s.getGraceEndsAt()) + " to keep full access.";
            case SUSPENDED -> "Your account is read-only because payment is overdue. Your data is safe: pay the open "
                    + "invoice under Billing to continue.";
            case CANCELLED -> "Your subscription is cancelled and ends on " + date(s.accessEndsAt())
                    + ". You can resume it before then.";
            case EXPIRED -> "Your subscription has ended. Your data is kept and readable: choose a plan under Billing "
                    + "to continue.";
        };
    }

    public static String date(LocalDateTime t) {
        return t == null ? "-" : DATE.format(t);
    }

    public static InvoiceView of(Invoice i) {
        return new InvoiceView(i.getId(), i.getNumber(), i.getStatus().name(), i.getPurpose().name(), i.getPlanCode(),
                i.getPlanName(), i.getBillingCycle().name(), i.getPeriodStart(), i.getPeriodEnd(), i.getCurrency(),
                i.getSubtotal(), i.getDiscount(), i.getDiscountReason(), i.getTaxName(), i.getTaxRate(),
                i.getTaxAmount(), i.getTotal(), i.getIssuedAt(), i.getDueAt(), i.getPaidAt(), i.getCustomerName());
    }

    public static PaymentView of(Payment p, String invoiceNumber) {
        return new PaymentView(p.getId(), p.getInvoiceId(), invoiceNumber, p.getGateway(), p.getStatus().name(),
                p.getReference(), p.getAmount(), p.getCurrency(), p.getPaidOn(), p.getSubmittedAt(), p.getSubmittedBy(),
                p.getRejectionReason(), p.getVerifiedAt());
    }
}

package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.common.event.EmailAttachment;
import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.platform.model.entity.Tenant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.util.List;

import static com.fms.hr_crm.platform.billing.SubscriptionViews.date;

/** Billing emails to the agency's owner: invoices, receipts, trial and payment reminders. Sent after commit. */
@Component
@RequiredArgsConstructor
@Slf4j
public class BillingNotices {

    private final ApplicationEventPublisher publisher;

    public void invoiceIssued(Invoice invoice, byte[] pdf) {
        send(invoice.getCustomerEmail(), "Invoice " + invoice.getNumber() + " for " + invoice.getCustomerName(),
                "Your invoice " + invoice.getNumber() + " for the " + invoice.getPlanName() + " plan is ready: "
                        + money(invoice.getCurrency(), invoice.getTotal()) + ".\n\n"
                        + "Pay it from Account > Billing in the app; the invoice is attached.",
                List.of(pdf(invoice, pdf)));
    }

    public void paymentConfirmed(Invoice invoice, byte[] pdf) {
        send(invoice.getCustomerEmail(), "Payment received for " + invoice.getNumber(),
                "Thank you. We received " + money(invoice.getCurrency(), invoice.getTotal()) + " for invoice "
                        + invoice.getNumber() + ". Your " + invoice.getPlanName() + " plan is active until "
                        + date(invoice.getPeriodEnd()) + ".\n\nThe paid invoice is attached.",
                List.of(pdf(invoice, pdf)));
    }

    public void paymentRejected(Invoice invoice, String reference, String reason) {
        send(invoice.getCustomerEmail(), "We could not confirm your payment for " + invoice.getNumber(),
                "We could not find the payment with transaction id " + reference + " for invoice "
                        + invoice.getNumber() + ".\n\nReason: " + reason + "\n\n"
                        + "Please check the transaction id, or pay again, from Account > Billing in the app.",
                List.of());
    }

    public void trialEnding(Tenant tenant, Subscription s) {
        send(tenant.getAdminEmail(), "Your free trial ends on " + date(s.getTrialEndsAt()),
                "Your free trial of " + tenant.getName() + " ends on " + date(s.getTrialEndsAt()) + ".\n\n"
                        + "Choose a plan and pay from Account > Billing to keep using everything without a break.",
                List.of());
    }

    public void trialEnded(Tenant tenant, Subscription s) {
        send(tenant.getAdminEmail(), "Your free trial has ended",
                SubscriptionViews.message(s) + "\n\nPay from Account > Billing in the app.", List.of());
    }

    public void pastDue(Tenant tenant, Subscription s) {
        send(tenant.getAdminEmail(), "Your renewal is unpaid",
                SubscriptionViews.message(s) + "\n\nPay from Account > Billing in the app.", List.of());
    }

    public void suspended(Tenant tenant, Subscription s) {
        send(tenant.getAdminEmail(), tenant.getName() + " is now read-only", SubscriptionViews.message(s), List.of());
    }

    public void ended(Tenant tenant, Subscription s) {
        send(tenant.getAdminEmail(), "Your subscription has ended", SubscriptionViews.message(s), List.of());
    }

    private void send(String to, String subject, String text, List<EmailAttachment> attachments) {
        if (to == null || to.isBlank()) {
            log.warn("Billing email '{}' not sent: no address", subject);
            return;
        }
        var html = "<p>" + HtmlUtils.htmlEscape(text).replace("\n\n", "</p><p>").replace("\n", "<br>") + "</p>";
        publisher.publishEvent(new EmailRequestedEvent(to, subject, text, html, attachments));
        log.info("Billing email to {}: {}", to, subject);
    }

    private static EmailAttachment pdf(Invoice invoice, byte[] content) {
        return new EmailAttachment(invoice.getNumber() + ".pdf", "application/pdf", content);
    }

    static String money(String currency, BigDecimal amount) {
        return currency + " " + amount.toPlainString();
    }
}

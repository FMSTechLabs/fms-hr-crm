package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.common.api.platform.TenantBillingApi.PaymentInstructions;

/**
 * A way customers pay. Billing logic only talks to this interface, so another provider (Razorpay, Stripe) can be
 * added as another implementation, with its checkout session in {@link #instructions} and its webhook confirming
 * payments through {@code PaymentService.confirm}, without touching subscriptions or invoices.
 */
public interface PaymentGateway {

    /** Stored on each payment, e.g. MANUAL_UPI. */
    String id();

    /** How the customer pays this invoice. */
    PaymentInstructions instructions(Invoice invoice, BillingSettings settings);

    /** The customer's payment reference, checked and normalised; a 400 for a malformed one. */
    String normaliseReference(String reference);

    /** Whether staff must confirm payments by hand (manual methods) or the provider confirms them. */
    boolean needsManualVerification();
}

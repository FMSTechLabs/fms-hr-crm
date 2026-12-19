package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.common.api.platform.TenantBillingApi.PaymentInstructions;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/**
 * Manual UPI: the customer pays our UPI id from any UPI app (the page shows a QR of the {@code upi://pay} link), then
 * reports the 12-digit UPI transaction id (UTR); platform staff confirm it against the bank statement.
 */
@Component
public class ManualUpiPaymentGateway implements PaymentGateway {

    public static final String ID = "MANUAL_UPI";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public PaymentInstructions instructions(Invoice invoice, BillingSettings settings) {
        if (settings.getUpiId() == null || settings.getUpiId().isBlank()) {
            return new PaymentInstructions(ID, null, settings.getPayeeName(), null, false, invoice.getTotal(),
                    invoice.getCurrency(), "Online payment is not set up yet. Please contact us to pay this invoice.");
        }
        var payeeName = settings.getPayeeName() == null ? "" : settings.getPayeeName();
        var link = "upi://pay?pa=" + enc(settings.getUpiId()) + "&pn=" + enc(payeeName)
                + "&am=" + invoice.getTotal().toPlainString() + "&cu=" + enc(invoice.getCurrency())
                + "&tn=" + enc(invoice.getNumber());
        return new PaymentInstructions(ID, settings.getUpiId(), payeeName, link,
                settings.isQrEnabled() && "INR".equals(invoice.getCurrency()), invoice.getTotal(), invoice.getCurrency(),
                "Pay with any UPI app, then enter the 12-digit UPI transaction id (UTR) from the app's receipt.");
    }

    @Override
    public String normaliseReference(String reference) {
        var utr = reference == null ? "" : reference.replaceAll("\\s", "");
        if (!utr.matches("\\d{12}")) {
            throw new IllegalArgumentException("The UPI transaction id (UTR) is the 12-digit number on your payment receipt");
        }
        return utr;
    }

    @Override
    public boolean needsManualVerification() {
        return true;
    }

    private static String enc(String value) {
        return UriUtils.encodeQueryParam(value, StandardCharsets.UTF_8);
    }
}

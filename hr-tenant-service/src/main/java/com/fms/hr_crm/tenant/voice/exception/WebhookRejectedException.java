package com.fms.hr_crm.tenant.voice.exception;

/** A provider webhook failed verification. Mapped to 401 with no detail in the response. */
public class WebhookRejectedException extends RuntimeException {

    public WebhookRejectedException(String message) {
        super(message);
    }
}

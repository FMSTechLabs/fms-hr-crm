package com.fms.hr_crm.notification.email;

/** Raised when the mail server refuses or cannot be reached. */
public class EmailDeliveryException extends RuntimeException {

    public EmailDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}

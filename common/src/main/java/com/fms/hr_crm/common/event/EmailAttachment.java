package com.fms.hr_crm.common.event;

/** A file sent with an email, such as an invoice PDF. */
public record EmailAttachment(String fileName, String contentType, byte[] content) {
}

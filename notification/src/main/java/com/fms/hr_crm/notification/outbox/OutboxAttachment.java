package com.fms.hr_crm.notification.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A file sent with an email, kept until the email is sent. */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class OutboxAttachment {

    @Column(name = "file_name", nullable = false, length = 200)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "content", nullable = false)
    private byte[] content;
}

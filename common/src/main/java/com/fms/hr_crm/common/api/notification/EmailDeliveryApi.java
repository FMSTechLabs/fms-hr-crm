package com.fms.hr_crm.common.api.notification;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Delivery status of outgoing emails, for platform staff: what went out, what is waiting, what gave up. */
public interface EmailDeliveryApi {

    /** Emails newest first; {@code status} null for all. Bodies are never included. */
    DeliveryPage list(String status, int page, int size);

    /** How many emails are in each status. */
    Map<String, Long> counts();

    /** Queues a dead email again now. */
    DeliveryView retry(UUID id);

    record DeliveryView(UUID id, String recipient, String subject, String status, int attempts, String lastError,
                        LocalDateTime createdAt, LocalDateTime nextAttemptAt, LocalDateTime sentAt) {
    }

    record DeliveryPage(List<DeliveryView> content, long totalElements, int page, int size) {
    }
}

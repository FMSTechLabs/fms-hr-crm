package com.fms.hr_crm.notification.api;

import com.fms.hr_crm.common.api.notification.EmailDeliveryApi;
import com.fms.hr_crm.notification.outbox.OutboxEmail;
import com.fms.hr_crm.notification.outbox.OutboxService;
import com.fms.hr_crm.notification.outbox.OutboxStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** In-process {@link EmailDeliveryApi} over the outbox. */
@Service
@RequiredArgsConstructor
public class EmailDeliveryApiAdapter implements EmailDeliveryApi {

    private final OutboxService outbox;

    @Override
    public DeliveryPage list(String status, int page, int size) {
        var result = outbox.list(parse(status), page, size);
        return new DeliveryPage(result.getContent().stream().map(EmailDeliveryApiAdapter::view).toList(),
                result.getTotalElements(), result.getNumber(), result.getSize());
    }

    @Override
    public Map<String, Long> counts() {
        var counts = new LinkedHashMap<String, Long>();
        outbox.counts().forEach((status, count) -> counts.put(status.name(), count));
        return counts;
    }

    @Override
    public DeliveryView retry(UUID id) {
        return view(outbox.retry(id));
    }

    private static OutboxStatus parse(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return OutboxStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown status: " + status);
        }
    }

    static DeliveryView view(OutboxEmail e) {
        return new DeliveryView(e.getId(), e.getRecipient(), e.getSubject(), e.getStatus().name(), e.getAttempts(),
                e.getLastError(), e.getCreatedAt(), e.getStatus() == OutboxStatus.PENDING ? e.getNextAttemptAt() : null,
                e.getSentAt());
    }
}

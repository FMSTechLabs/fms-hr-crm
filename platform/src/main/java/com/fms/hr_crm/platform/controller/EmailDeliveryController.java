package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.common.api.notification.EmailDeliveryApi;
import com.fms.hr_crm.common.api.notification.EmailDeliveryApi.DeliveryPage;
import com.fms.hr_crm.common.api.notification.EmailDeliveryApi.DeliveryView;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** Email delivery status for platform support (SUPPORT_ACTIONS): the outbox, its counts, and retrying dead emails. */
@RestController
@RequestMapping("/api/platform/notifications/emails")
@RequiredArgsConstructor
public class EmailDeliveryController {

    private final EmailDeliveryApi deliveries;

    @GetMapping
    public DeliveryPage list(@RequestParam(required = false) String status,
                             @RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "50") int size) {
        return deliveries.list(status, page, size);
    }

    @GetMapping("/counts")
    public Map<String, Long> counts() {
        return deliveries.counts();
    }

    @PostMapping("/{id}/retry")
    public DeliveryView retry(@PathVariable UUID id) {
        return deliveries.retry(id);
    }
}

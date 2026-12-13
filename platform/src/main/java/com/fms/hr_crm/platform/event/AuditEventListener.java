package com.fms.hr_crm.platform.event;

import com.fms.hr_crm.platform.service.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Listens for {@link PlatformAuditEvent} published by service classes and
 * persists the record via {@link AuditService}.
 *
 * <p>Adding more listeners (e.g. NotificationListener, AnalyticsListener) for
 * the same event requires zero changes to the publishing services.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditEventListener {

    private final AuditService auditService;

    @EventListener
    public void onAuditEvent(PlatformAuditEvent event) {
        log.debug("Audit event received: [{}] by {}", event.getAction(), event.getActorEmail());
        auditService.log(
                event.getTenantId(),
                event.getActorEmail(),
                event.getAction().name(),
                event.getDetails()
        );
    }
}

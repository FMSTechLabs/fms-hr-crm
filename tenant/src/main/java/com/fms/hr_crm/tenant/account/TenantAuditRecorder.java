package com.fms.hr_crm.tenant.account;

import com.fms.hr_crm.common.event.TenantAuditEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Writes what a tenant's people do to the agency's audit history (recorded by the platform module, inside the same
 * transaction). The actor is the signed-in user, or {@code system} for work no one signed in started.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantAuditRecorder {

    static final String SYSTEM = "system";

    private final ApplicationEventPublisher publisher;

    public void record(UUID tenantId, String action, String details) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        var actor = auth != null && auth.isAuthenticated() && auth.getName() != null ? auth.getName() : SYSTEM;
        log.debug("Audit [{}] in tenant {} by {}", action, tenantId, actor);
        publisher.publishEvent(new TenantAuditEvent(tenantId, actor, action, details));
    }
}

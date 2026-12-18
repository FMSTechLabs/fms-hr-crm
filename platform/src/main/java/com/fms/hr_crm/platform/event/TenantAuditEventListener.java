package com.fms.hr_crm.platform.event;

import com.fms.hr_crm.common.event.TenantAuditEvent;
import com.fms.hr_crm.platform.service.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Records what a tenant's own people did (published by the tenant module) in the audit log. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantAuditEventListener {

    private final AuditService auditService;

    @EventListener
    public void onTenantAudit(TenantAuditEvent event) {
        log.debug("Tenant audit event: [{}] in tenant {}", event.action(), event.tenantId());
        auditService.log(event.tenantId(), event.actorEmail(), event.action(), event.details());
    }
}

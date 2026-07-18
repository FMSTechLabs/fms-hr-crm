package com.fms.hr_crm.platform.event;

import com.fms.hr_crm.platform.model.enums.AuditAction;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.util.UUID;

/**
 * Published by service classes after every successful mutation.
 * {@link AuditEventListener} handles this event and persists the audit record,
 * decoupling services from {@code AuditService}.
 */
@Getter
public class PlatformAuditEvent extends ApplicationEvent {

    private final UUID tenantId;     // null for platform-level actions
    private final String actorEmail;
    private final AuditAction action;
    private final String details;

    public PlatformAuditEvent(Object source, UUID tenantId,
                               String actorEmail, AuditAction action, String details) {
        super(source);
        this.tenantId    = tenantId;
        this.actorEmail  = actorEmail;
        this.action      = action;
        this.details     = details;
    }
}

package com.fms.hr_crm.platform.event;

import com.fms.hr_crm.common.event.TenantAuditEvent;
import com.fms.hr_crm.platform.service.AuditService;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TenantAuditEventListenerTest {

    @Test
    void recordsTheTenantsEventInTheAuditLog() {
        var auditService = mock(AuditService.class);
        var tenant = UUID.randomUUID();
        new TenantAuditEventListener(auditService).onTenantAudit(new TenantAuditEvent(tenant, "o@x", "ROLE_CREATED", "d"));
        verify(auditService).log(tenant, "o@x", "ROLE_CREATED", "d");
    }
}

package com.fms.hr_crm.tenant.account;

import com.fms.hr_crm.common.event.TenantAuditEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TenantAuditRecorderTest {

    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final TenantAuditRecorder recorder = new TenantAuditRecorder(publisher);
    private final UUID tenant = UUID.randomUUID();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void theSignedInUserIsTheActor() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("o@acme.local", null, List.of()));
        recorder.record(tenant, "ROLE_CREATED", "d");
        verify(publisher).publishEvent(new TenantAuditEvent(tenant, "o@acme.local", "ROLE_CREATED", "d"));
    }

    @Test
    void workNoOneSignedInStartedIsBySystem() {
        recorder.record(tenant, "USER_INVITED", "d");
        verify(publisher).publishEvent(new TenantAuditEvent(tenant, "system", "USER_INVITED", "d"));
    }
}

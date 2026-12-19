package com.fms.hr_crm.tenant.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.common.api.platform.PlanLimits;
import com.fms.hr_crm.common.api.platform.SubscriptionAccess;
import com.fms.hr_crm.common.api.platform.SubscriptionAccessApi;
import com.fms.hr_crm.tenant.security.TenantUser;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionWriteFilterTest {

    private final SubscriptionAccessApi api = mock(SubscriptionAccessApi.class);
    private final SubscriptionWriteFilter filter = new SubscriptionWriteFilter(api, new ObjectMapper());
    private final UUID tenant = UUID.randomUUID();

    private void signIn() {
        var user = new TenantUser(UUID.randomUUID(), "u@x", "TENANT_OWNER", tenant, "TENANT", null);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private void access(boolean writable) {
        when(api.access(tenant)).thenReturn(new SubscriptionAccess(writable ? "ACTIVE" : "SUSPENDED", "STARTER",
                writable, writable ? null : "read-only", Set.of(), PlanLimits.unlimited()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void changesAreRefusedWhileReadOnly() throws Exception {
        signIn();
        access(false);
        var chain = mock(FilterChain.class);
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", "/api/tenant/agent/leads"), response, chain);
        assertThat(response.getStatus()).isEqualTo(402);
        assertThat(response.getContentAsString()).contains("SUBSCRIPTION_READ_ONLY", "read-only");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void readingPayingAndWritableTenantsPass() throws Exception {
        signIn();
        access(false);
        var chain = mock(FilterChain.class);
        filter.doFilter(new MockHttpServletRequest("GET", "/api/tenant/agent/leads"), new MockHttpServletResponse(), chain);
        filter.doFilter(new MockHttpServletRequest("POST", "/api/tenant/billing/plan"), new MockHttpServletResponse(), chain);
        access(true);
        filter.doFilter(new MockHttpServletRequest("POST", "/api/tenant/agent/leads"), new MockHttpServletResponse(), chain);
        SecurityContextHolder.clearContext();
        filter.doFilter(new MockHttpServletRequest("POST", "/api/tenant/agent/leads"), new MockHttpServletResponse(), chain);
        verify(chain, org.mockito.Mockito.times(4)).doFilter(any(), any());
    }
}

package com.fms.hr_crm.common.tenant;

import com.fms.hr_crm.common.security.VerifiedToken;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantContextFilterTest {

    private final TenantContextFilter filter = new TenantContextFilter();
    private final UUID tenantId = UUID.randomUUID();

    private TenantContext.Scope seenBy(MockHttpServletRequest request) throws Exception {
        var seen = new AtomicReference<TenantContext.Scope>();
        filter.doFilter(request, new MockHttpServletResponse(),
                (req, res) -> seen.set(TenantContext.current().orElse(null)));
        return seen.get();
    }

    private static VerifiedToken token(UUID tenantId, String userType) {
        return new VerifiedToken("u@a.local", UUID.randomUUID(), "TENANT_AGENT", tenantId, userType,
                UUID.randomUUID(), UUID.randomUUID());
    }

    @Test
    void tenantUsersRunInTheirTenantForTheRequestOnly() throws Exception {
        var request = new MockHttpServletRequest();
        request.setAttribute(VerifiedToken.REQUEST_ATTRIBUTE, token(tenantId, "TENANT"));

        var scope = seenBy(request);

        assertThat(scope.tenantId()).isEqualTo(tenantId);
        assertThat(scope.schema()).isEqualTo(TenantSchemas.forTenant(tenantId));
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void requestsWithoutAVerifiedTokenGetNoTenantWhateverTheyClaim() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Tenant-Id", tenantId.toString());
        request.addParameter("tenantId", tenantId.toString());
        assertThat(seenBy(request)).isNull();
    }

    @Test
    void platformUsersGetNoTenant() throws Exception {
        var request = new MockHttpServletRequest();
        request.setAttribute(VerifiedToken.REQUEST_ATTRIBUTE, token(null, "PLATFORM"));
        assertThat(seenBy(request)).isNull();
    }

    @Test
    void checkedExceptionsFromTheChainPassThroughAndTheTenantIsCleared() {
        var request = new MockHttpServletRequest();
        request.setAttribute(VerifiedToken.REQUEST_ATTRIBUTE, token(tenantId, "TENANT"));
        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            throw new IOException("client went away");
        })).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest() {{
            setAttribute(VerifiedToken.REQUEST_ATTRIBUTE, token(tenantId, "TENANT"));
        }}, new MockHttpServletResponse(), (req, res) -> {
            throw new ServletException("broken");
        })).isInstanceOf(ServletException.class);
        assertThat(TenantContext.current()).isEmpty();
    }
}

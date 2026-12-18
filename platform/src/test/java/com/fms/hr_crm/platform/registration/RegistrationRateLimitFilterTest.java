package com.fms.hr_crm.platform.registration;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RegistrationRateLimitFilterTest {

    private MockHttpServletResponse call(RegistrationRateLimitFilter filter, String method, String path, String ip)
            throws Exception {
        var request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(ip);
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void limitsSignUpsPerAddress() throws Exception {
        var filter = new RegistrationRateLimitFilter(true, new RegistrationRateLimitProperties(2, Duration.ofHours(1)));
        assertThat(call(filter, "POST", "/api/public/register", "1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "POST", "/api/public/register", "1.1.1.1").getStatus()).isEqualTo(200);
        var blocked = call(filter, "POST", "/api/public/register", "1.1.1.1");
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isNotBlank();
        assertThat(call(filter, "POST", "/api/public/register", "2.2.2.2").getStatus()).isEqualTo(200);
        assertThat(call(filter, "GET", "/api/public/plans", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    void doesNothingWhenSwitchedOff() throws Exception {
        var filter = new RegistrationRateLimitFilter(false, new RegistrationRateLimitProperties(1, Duration.ofHours(1)));
        call(filter, "POST", "/api/public/register", "1.1.1.1");
        assertThat(call(filter, "POST", "/api/public/register", "1.1.1.1").getStatus()).isEqualTo(200);
    }
}

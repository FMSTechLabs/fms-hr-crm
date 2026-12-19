package com.fms.hr_crm.auth.ratelimit;

import com.fms.hr_crm.common.ratelimit.RateLimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class AuthRateLimitFilterTest {

    private final RateLimit twoPerHour = new RateLimit(2, Duration.ofHours(1));

    private MockHttpServletResponse call(AuthRateLimitFilter filter, String method, String path, String ip)
            throws Exception {
        var request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(ip);
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void blocksAnAddressOverTheLimitAndLeavesOthersAlone() throws Exception {
        var filter = new AuthRateLimitFilter(new RateLimitProperties(true, twoPerHour, null, null, null));
        assertThat(call(filter, "POST", "/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "POST", "/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
        var blocked = call(filter, "POST", "/auth/login", "1.1.1.1");
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isNotBlank();
        assertThat(blocked.getContentAsString()).contains("Too many requests");

        assertThat(call(filter, "POST", "/auth/login", "2.2.2.2").getStatus()).isEqualTo(200);
        assertThat(call(filter, "GET", "/auth/sessions", "1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(call(filter, "POST", "/auth/refresh", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    void doesNothingWhenDisabled() throws Exception {
        var filter = new AuthRateLimitFilter(new RateLimitProperties(false, twoPerHour, null, null, null));
        for (int i = 0; i < 5; i++) {
            assertThat(call(filter, "POST", "/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
        }
    }
}

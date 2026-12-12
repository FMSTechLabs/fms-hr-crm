package com.fms.hr_crm.common.feign;

import feign.RequestTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;

class AuthorizationForwardingInterceptorTest {

    private final AuthorizationForwardingInterceptor interceptor = new AuthorizationForwardingInterceptor();

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void copiesCallerAuthorizationHeader() {
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer abc");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        var template = new RequestTemplate();
        interceptor.apply(template);
        assertThat(template.headers().get("Authorization")).containsExactly("Bearer abc");
    }

    @Test
    void doesNothingOutsideAWebRequest() {
        var template = new RequestTemplate();
        interceptor.apply(template);
        assertThat(template.headers()).doesNotContainKey("Authorization");
    }
}

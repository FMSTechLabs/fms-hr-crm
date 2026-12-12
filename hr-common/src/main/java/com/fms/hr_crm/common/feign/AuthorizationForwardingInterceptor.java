package com.fms.hr_crm.common.feign;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Copies the caller's {@code Authorization} header onto outgoing Feign requests,
 * so downstream services can check who is acting (e.g. auth-service only lets
 * admins register users). Does nothing outside a servlet request.
 */
@Slf4j
public class AuthorizationForwardingInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        if (template.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
            return;
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            var header = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && !header.isBlank()) {
                template.header(HttpHeaders.AUTHORIZATION, header);
                log.debug("Forwarding Authorization header to {}", template.url());
            }
        }
    }
}

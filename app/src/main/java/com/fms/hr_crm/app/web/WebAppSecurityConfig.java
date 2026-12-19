package com.fms.hr_crm.app.web;

import com.fms.hr_crm.common.security.SecurityChainOrder;
import com.fms.hr_crm.common.security.SecurityHeaders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security chain for the web app's pages and files when this app serves them ({@code app.web.dir} set): GET and
 * HEAD on any path the backend does not own are public (the pages hold no data; every API call needs a token),
 * with a content security policy for a browser app instead of the API's deny-everything one.
 * Runs just before the fallback chain, so module chains and backend paths are never matched here.
 */
@Configuration
@ConditionalOnExpression("!'${app.web.dir:}'.isBlank()")
public class WebAppSecurityConfig {

    @Bean
    @Order(SecurityChainOrder.WEB_APP)
    public SecurityFilterChain webAppSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher(request ->
                    (HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod()))
                            && !WebAppPaths.isBackendPath(request.getRequestURI().substring(request.getContextPath().length())))
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        SecurityHeaders.applyForWebApp(http);
        return http.build();
    }
}

package com.fms.hr_crm.platform.config;

import com.fms.hr_crm.common.security.SecurityChainOrder;
import com.fms.hr_crm.platform.registration.RegistrationRateLimitFilter;
import com.fms.hr_crm.platform.registration.RegistrationRateLimitProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * The public website's API ({@code /api/public/**}): plans and sign-up, open to anyone, with no token read. Owned by
 * the platform module, which creates tenants.
 */
@Configuration
@EnableConfigurationProperties(RegistrationRateLimitProperties.class)
public class PublicSecurityConfig {

    @Bean
    @Order(SecurityChainOrder.PUBLIC)
    public SecurityFilterChain publicSecurityFilterChain(HttpSecurity http, RegistrationRateLimitFilter rateLimitFilter)
            throws Exception {
        http
            .securityMatcher("/api/public/**")
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/public/plans", "/api/public/registrations/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/public/register").permitAll()
                .anyRequest().denyAll())
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class);
        com.fms.hr_crm.common.security.SecurityHeaders.apply(http);
        return http.build();
    }

    /** The rate-limit filter runs inside this chain only, never as a servlet filter on every request. */
    @Bean
    public FilterRegistrationBean<RegistrationRateLimitFilter> registrationRateLimitFilterRegistration(
            RegistrationRateLimitFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}

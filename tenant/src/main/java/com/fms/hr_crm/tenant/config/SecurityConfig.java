package com.fms.hr_crm.tenant.config;

import com.fms.hr_crm.common.security.SecurityChainOrder;
import com.fms.hr_crm.tenant.security.JwtAuthFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.common.api.platform.SubscriptionAccessApi;
import com.fms.hr_crm.tenant.billing.SubscriptionWriteFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Security for the tenant module's URLs only. Every endpoint needs a permission (see
 * {@link TenantEndpointPermissions}); the role only decides which permissions a user has.
 * (the tenant CRM and AI Calling Centre). Other modules own their own chains;
 * CORS comes from the app's shared {@code corsConfigurationSource} bean.
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(SecurityChainOrder.TENANT)
    public SecurityFilterChain tenantSecurityFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter,
                                                         SubscriptionAccessApi subscriptionAccessApi,
                                                         ObjectMapper objectMapper) throws Exception {
        http
            .securityMatcher("/api/tenant/**")
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> {
                // AI Calling Centre. Provider webhooks carry no user JWT; they are verified per provider instead.
                auth.requestMatchers(HttpMethod.POST, "/api/tenant/voice/webhooks/**").permitAll();
                TenantEndpointPermissions.apply(auth);
                auth.anyRequest().authenticated();
            })
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            // suspended or expired subscriptions are read-only
            .addFilterAfter(new SubscriptionWriteFilter(subscriptionAccessApi, objectMapper), JwtAuthFilter.class);
        com.fms.hr_crm.common.security.SecurityHeaders.apply(http);
        return http.build();
    }

    /** The JWT filter runs inside this chain only, never as a servlet filter on every request. */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> tenantJwtFilterRegistration(JwtAuthFilter jwtAuthFilter) {
        var registration = new FilterRegistrationBean<>(jwtAuthFilter);
        registration.setEnabled(false);
        return registration;
    }
}

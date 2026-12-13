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
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Security for the tenant module's URLs only (the tenant CRM and AI Calling Centre). Other modules own their own chains;
 * CORS comes from the app's shared {@code corsConfigurationSource} bean.
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(SecurityChainOrder.TENANT)
    public SecurityFilterChain tenantSecurityFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter) throws Exception {
        http
            .securityMatcher("/api/tenant/**")
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/tenant/admin/**").hasRole("TENANT_ADMIN")
                .requestMatchers("/api/tenant/agent/**").hasAnyRole("TENANT_ADMIN", "TENANT_AGENT")
                // AI Calling Centre. Provider webhooks carry no user JWT; they are verified per provider instead.
                .requestMatchers(HttpMethod.POST, "/api/tenant/voice/webhooks/**").permitAll()
                .requestMatchers("/api/tenant/voice/calls/**", "/api/tenant/voice/calls").hasAnyRole("TENANT_ADMIN", "TENANT_AGENT")
                .requestMatchers("/api/tenant/voice/**").hasRole("TENANT_ADMIN")
                .requestMatchers("/api/tenant/viewer/**").hasAnyRole("TENANT_ADMIN", "TENANT_AGENT", "TENANT_VIEWER")
                .anyRequest().authenticated()
            )
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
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

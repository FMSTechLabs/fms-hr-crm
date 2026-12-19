package com.fms.hr_crm.platform.config;

import com.fms.hr_crm.common.security.SecurityChainOrder;
import com.fms.hr_crm.platform.security.JwtAuthFilter;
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
 * Security for the platform module's URLs only (the platform back office). Other modules own their own chains;
 * CORS comes from the app's shared {@code corsConfigurationSource} bean.
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(SecurityChainOrder.PLATFORM)
    public SecurityFilterChain platformSecurityFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter) throws Exception {
        http
            .securityMatcher("/api/platform/**")
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Platform back office, by permission (see RolePermissions)
                .requestMatchers(HttpMethod.GET, "/api/platform/audit").hasAuthority("AUDIT_VIEW")
                .requestMatchers(HttpMethod.GET, "/api/platform/dashboard", "/api/platform/stats")
                    .hasAuthority("PLATFORM_REPORTS_VIEW")
                .requestMatchers("/api/platform/account-requests", "/api/platform/account-requests/**")
                    .hasAuthority("SUPPORT_ACTIONS")
                .requestMatchers("/api/platform/billing/**").hasAuthority("SUBSCRIPTIONS_MANAGE")
                .requestMatchers("/api/platform/notifications/**").hasAuthority("SUPPORT_ACTIONS")
                .requestMatchers(HttpMethod.GET, "/api/platform/**").hasAuthority("TENANTS_VIEW")
                .requestMatchers("/api/platform/reset-password", "/api/platform/unlock-user").hasAuthority("SUPPORT_ACTIONS")
                .requestMatchers("/api/platform/plans", "/api/platform/plans/**").hasAuthority("SUBSCRIPTIONS_MANAGE")
                .requestMatchers("/api/platform/tenants/*/subscription/**", "/api/platform/tenants/*/subscription",
                        "/api/platform/tenants/*/license").hasAuthority("SUBSCRIPTIONS_MANAGE")
                .anyRequest().hasAuthority("TENANTS_MANAGE")
            )
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        com.fms.hr_crm.common.security.SecurityHeaders.apply(http);
        return http.build();
    }

    /** The JWT filter runs inside this chain only, never as a servlet filter on every request. */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> platformJwtFilterRegistration(JwtAuthFilter jwtAuthFilter) {
        var registration = new FilterRegistrationBean<>(jwtAuthFilter);
        registration.setEnabled(false);
        return registration;
    }
}

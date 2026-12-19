package com.fms.hr_crm.notification.config;

import com.fms.hr_crm.common.security.SecurityChainOrder;
import com.fms.hr_crm.notification.security.NotificationAuthFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** Security for {@code /api/notifications/**}: any signed-in person, platform or tenant, reaches their own inbox. */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(SecurityChainOrder.NOTIFICATION)
    public SecurityFilterChain notificationSecurityFilterChain(HttpSecurity http, NotificationAuthFilter filter) throws Exception {
        http
            .securityMatcher("/api/notifications/**")
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        com.fms.hr_crm.common.security.SecurityHeaders.apply(http);
        return http.build();
    }

    /** The filter runs inside this chain only. */
    @Bean
    public FilterRegistrationBean<NotificationAuthFilter> notificationAuthFilterRegistration(NotificationAuthFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}

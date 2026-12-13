package com.fms.hr_crm.lead.config;

import com.fms.hr_crm.common.security.SecurityChainOrder;
import com.fms.hr_crm.lead.security.JwtAuthFilter;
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
 * Security for the lead module's URLs only (recruitment leads, recruiters and the lead dashboard). Other modules own their own chains;
 * CORS comes from the app's shared {@code corsConfigurationSource} bean.
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(SecurityChainOrder.LEAD)
    public SecurityFilterChain leadSecurityFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter) throws Exception {
        http
            .securityMatcher("/api/leads/**", "/api/recruiters/**", "/api/dashboard/**")
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // calling-service endpoints; they check the X-Internal-Service header themselves
                .requestMatchers("/api/leads/internal/**").permitAll()
                // Only tenant admins onboard or deactivate recruiters
                .requestMatchers(HttpMethod.POST, "/api/recruiters/**").hasRole("TENANT_ADMIN")
                // Viewers may read; admins and agents may change leads
                .requestMatchers(HttpMethod.GET, "/api/**")
                    .hasAnyRole("TENANT_ADMIN", "TENANT_AGENT", "TENANT_VIEWER")
                .anyRequest().hasAnyRole("TENANT_ADMIN", "TENANT_AGENT")
            )
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** The JWT filter runs inside this chain only, never as a servlet filter on every request. */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> leadJwtFilterRegistration(JwtAuthFilter jwtAuthFilter) {
        var registration = new FilterRegistrationBean<>(jwtAuthFilter);
        registration.setEnabled(false);
        return registration;
    }
}

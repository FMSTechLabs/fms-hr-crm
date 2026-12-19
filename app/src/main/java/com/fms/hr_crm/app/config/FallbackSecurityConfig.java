package com.fms.hr_crm.app.config;

import com.fms.hr_crm.common.security.SecurityChainOrder;
import com.fms.hr_crm.common.security.SecurityHeaders;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/**
 * Last security chain: everything no module claims. Health checks, the H2 console and the error
 * page are open; metrics need the METRICS_TOKEN; any other URL answers 401, so a new endpoint is never public by accident.
 */
@Configuration
@EnableWebSecurity
public class FallbackSecurityConfig {

    @Bean
    @Order(SecurityChainOrder.FALLBACK)
    public SecurityFilterChain fallbackSecurityFilterChain(HttpSecurity http, MetricsTokenAuthorization metricsToken) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info", "/h2-console/**", "/error").permitAll()
                // API docs; springdoc.api-docs.enabled is false in prod, so these answer 404 there
                .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll()
                .requestMatchers("/actuator/prometheus", "/actuator/metrics", "/actuator/metrics/**").access(metricsToken)
                .anyRequest().denyAll()
            )
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        SecurityHeaders.applyAllowingH2Console(http); // H2 console frames in development
        return http.build();
    }
}

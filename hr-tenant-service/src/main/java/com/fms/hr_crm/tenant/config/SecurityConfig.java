package com.fms.hr_crm.tenant.config;

import com.fms.hr_crm.tenant.security.JwtAuthFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // /internal/** is service-to-service only and is not routed by the gateway
                .requestMatchers("/actuator/**", "/internal/**", "/error").permitAll()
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

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:5173", "http://localhost:3000"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}

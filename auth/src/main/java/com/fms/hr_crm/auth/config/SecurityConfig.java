package com.fms.hr_crm.auth.config;

import com.fms.hr_crm.common.security.SecurityChainOrder;
import com.fms.hr_crm.auth.ratelimit.AuthRateLimitFilter;
import com.fms.hr_crm.auth.security.JwtAuthFilter;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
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

/**
 * Security for the auth module's URLs only (sign-in, tokens, users). Other modules own their own chains;
 * CORS comes from the app's shared {@code corsConfigurationSource} bean.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Order(SecurityChainOrder.AUTH)
    public SecurityFilterChain authSecurityFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter,
                                                       AuthRateLimitFilter rateLimitFilter) throws Exception {
        http
            .securityMatcher("/auth/**")
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/auth/login", "/auth/refresh", "/auth/validate", "/auth/logout",
                        "/auth/invitations/preview", "/auth/invitations/accept",
                        "/auth/password/forgot", "/auth/password/reset", "/auth/email/verify").permitAll()
                // Only admins may create users; UserAdministrationPolicy also keeps tenant admins inside their tenant
                .requestMatchers("/auth/register").hasAnyAuthority("PLATFORM_USERS_MANAGE", "USERS_CREATE")
                .anyRequest().authenticated()
            )
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(jwtAuthFilter, AuthRateLimitFilter.class);
        com.fms.hr_crm.common.security.SecurityHeaders.apply(http);
        return http.build();
    }

    /** The JWT filter runs inside this chain only, never as a servlet filter on every request. */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> authJwtFilterRegistration(JwtAuthFilter jwtAuthFilter) {
        var registration = new FilterRegistrationBean<>(jwtAuthFilter);
        registration.setEnabled(false);
        return registration;
    }
}

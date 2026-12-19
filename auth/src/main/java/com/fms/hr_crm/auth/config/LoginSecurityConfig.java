package com.fms.hr_crm.auth.config;

import com.fms.hr_crm.auth.login.LoginProtectionProperties;
import com.fms.hr_crm.auth.login.RefreshTokenProperties;
import com.fms.hr_crm.auth.ratelimit.AuthRateLimitFilter;
import com.fms.hr_crm.auth.ratelimit.RateLimitProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Settings for refresh tokens, lockout and rate limiting. */
@Configuration
@EnableConfigurationProperties({RefreshTokenProperties.class, LoginProtectionProperties.class, RateLimitProperties.class})
public class LoginSecurityConfig {

    /** The rate-limit filter runs inside the auth security chain only, not as a servlet filter on every request. */
    @Bean
    public FilterRegistrationBean<AuthRateLimitFilter> authRateLimitFilterRegistration(AuthRateLimitFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}

package com.fms.hr_crm.tenant.voice.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

import java.time.Clock;

/**
 * Wiring for the AI Calling Centre. Method security is enabled so the voice controllers can use
 * {@code @PreAuthorize}; existing controllers carry no annotations and are unaffected.
 */
@Configuration
@EnableConfigurationProperties({VoiceProperties.class, VoiceCallingProperties.class})
@EnableScheduling
@EnableMethodSecurity
public class VoiceConfig {

    @Bean
    @ConditionalOnMissingBean
    public Clock clock() {
        return Clock.systemUTC();
    }
}

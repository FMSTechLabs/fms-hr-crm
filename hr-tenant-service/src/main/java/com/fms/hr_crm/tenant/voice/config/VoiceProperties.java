package com.fms.hr_crm.tenant.voice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Global switches for the AI Calling Centre ({@code voice.*}).
 *
 * @param sandboxEnabled       when true only the mock provider can place calls (default: true)
 * @param liveCallsAuthorized  must be explicitly set to true before any real provider may dial (default: false)
 * @param publicWebhookBaseUrl public base URL providers use to reach the webhook endpoint
 */
@ConfigurationProperties(prefix = "voice")
public record VoiceProperties(
        @DefaultValue("true") boolean sandboxEnabled,
        @DefaultValue("false") boolean liveCallsAuthorized,
        String publicWebhookBaseUrl
) {}

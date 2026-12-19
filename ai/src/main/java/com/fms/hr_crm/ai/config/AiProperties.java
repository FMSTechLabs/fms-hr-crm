package com.fms.hr_crm.ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * {@code app.ai.*}. AI is off unless {@code enabled} is true and {@code ANTHROPIC_API_KEY} is set. The key is never
 * logged ({@link #toString()} leaves it out).
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    private boolean enabled = false;
    /** From the ANTHROPIC_API_KEY environment variable only. */
    private String apiKey;
    private String model = "claude-opus-5-5";
    /** Only for tests (WireMock); empty means Anthropic's own API. */
    private String baseUrl;
    private Duration timeout = Duration.ofSeconds(90);
    private long maxTokens = 8000;
    /** low, medium, high, xhigh or max. Scoring a lead is a classification task: low is enough. */
    private String effort = "low";
    /** Retry a refused request on another model chosen by the API (server-side fallback). */
    private boolean fallbacks = true;

    public boolean isConfigured() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }

    @Override
    public String toString() {
        return "AiProperties{enabled=" + enabled + ", keySet=" + (apiKey != null && !apiKey.isBlank()) + ", model=" + model
                + ", effort=" + effort + ", fallbacks=" + fallbacks + "}";
    }
}
